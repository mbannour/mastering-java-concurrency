import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;

/**
 * Step 5, deliberately broken: several requests on one connection, with a new FrameReader for
 * each one, so whatever the previous reader read ahead is lost. Written for this edition.
 */
public class Step5FreshReader {
  static final int MAX_REQUESTS = 4;

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 5 listening on " + listener.getLocalSocketAddress());
      while (true) {
        try (Socket client = listener.accept()) {
          handle(client);
        } catch (IOException e) {
          System.out.println("Client failed: " + e);
        }
      }
    }
  }

  static void handle(Socket client) throws IOException {
    OutputStream out = client.getOutputStream();
    for (int i = 0; i < MAX_REQUESTS; i++) {
      FrameReader reader = FrameReader.socket(client);   // a new reader each time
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
        System.out.println(client.getRemoteSocketAddress()
            + "  (no request within 2 s)");
        error(408).write(out, false, false);
        return;
      }
      if (request == null) return;
      System.out.println(client.getRemoteSocketAddress() + "  "
          + request.method() + " " + request.target());
      boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS;
      dispatch(request).write(out, keep, request.method().equals("HEAD"));
      if (!keep) return;
    }
  }

  static HttpResponse dispatch(HttpRequest request) {
    String method = request.method();
    if (method.equals("POST") && request.target().equals("/echo")) {
      return new HttpResponse(200, "OK", request.body(),
          "application/octet-stream", "");
    }
    if (!method.equals("GET") && !method.equals("HEAD")) {
      return new HttpResponse(405, "Method Not Allowed", new byte[0],
          "text/plain", "GET, HEAD");
    }
    return switch (request.target()) {
      case "/hello" -> HttpResponse.text(200, "OK", "Hello World");
      case "/health" -> HttpResponse.text(200, "OK", "UP");
      case "/echo" -> new HttpResponse(405, "Method Not Allowed", new byte[0],
          "text/plain", "POST");
      default -> HttpResponse.text(404, "Not Found", "Not found");
    };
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
