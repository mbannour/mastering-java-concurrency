import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;

/**
 * Step 2: the protocol loop takes a frozen Router and survives its handlers.
 * Leaves undone: the server still cannot be asked to stop. Written for this edition.
 */
public class Step2Boundary {
  static final int MAX_REQUESTS = 4;

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    Router router = new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/version", r -> HttpResponse.text(200, "OK", "0.4"))
        .add("POST", "/echo", r -> new HttpResponse(200, "OK", r.body(),
            "application/octet-stream", ""))
        .add("GET", "/fail", r -> { throw new IllegalStateException("a bug in this handler"); })
        .build();

    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 2 listening on " + listener.getLocalSocketAddress());
      while (true) {
        try (Socket client = listener.accept()) {
          handle(client, router);
        } catch (IOException e) {
          System.out.println("Client failed: " + e);
        }
      }
    }
  }

  static void handle(Socket client, Router router) throws IOException {
    FrameReader reader = FrameReader.socket(client);
    OutputStream out = client.getOutputStream();
    for (int i = 0; i < MAX_REQUESTS; i++) {
      HttpRequest request;
      try {
        request = HttpParser.read(reader);
      } catch (HttpParser.Error e) {
        error(e.status).write(out, false, false);
        return;
      } catch (FrameReader.TooLarge e) {
        error(431).write(out, false, false);
        return;
      } catch (EOFException e) {
        error(400).write(out, false, false);
        return;
      } catch (SocketTimeoutException e) {
        error(408).write(out, false, false);
        return;
      }
      if (request == null) return;
      boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS;
      boolean head = request.method().equals("HEAD");
      HttpResponse response;
      try {
        response = router.dispatch(request);
      } catch (RuntimeException e) {
        System.out.println("Handler failed: " + e);
        HttpResponse.text(500, "Internal Server Error", "").write(out, false, head);
        return;
      }
      response.write(out, keep, head);
      if (!keep) return;
    }
  }

  static HttpResponse error(int status) {
    String reason = switch (status) {
      case 408 -> "Request Timeout";
      case 413 -> "Content Too Large";
      case 414 -> "URI Too Long";
      case 417 -> "Expectation Failed";
      case 431 -> "Request Header Fields Too Large";
      default -> "Bad Request";
    };
    return HttpResponse.text(status, reason, "");
  }
}
