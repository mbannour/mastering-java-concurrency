import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;

/**
 * Step 4: HttpParser states a limit for every part of a request and reads the body.
 * Leaves undone: every reply closes the connection. Written for this edition.
 */
public class Step4Strict {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 4 listening on " + listener.getLocalSocketAddress());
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
    FrameReader reader = FrameReader.socket(client);
    OutputStream out = client.getOutputStream();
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
    System.out.println(client.getRemoteSocketAddress() + "  "
        + request.method() + " " + request.target());
    dispatch(request).write(out, false, request.method().equals("HEAD"));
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
