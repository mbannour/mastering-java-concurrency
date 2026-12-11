import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Step 1: routes are data, and dispatch is a lookup.
 * Deliberately broken twice: a handler that throws ends the server, and any code can change
 * the static table while it is in use.
 * Written for this edition.
 */
public class Step1Table {
  static final int MAX_REQUESTS = 4;

  /** What a route does: a request value in, a response value out. */
  @FunctionalInterface interface Handler { HttpResponse handle(HttpRequest request); }

  /** path -> method -> handler */
  static final Map<String, Map<String, Handler>> ROUTES = new HashMap<>();

  static void route(String method, String path, Handler handler) {
    ROUTES.computeIfAbsent(path, p -> new HashMap<>()).put(method, handler);
  }

  static {
    route("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"));
    route("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"));
    route("GET", "/version", r -> HttpResponse.text(200, "OK", "0.4"));
    route("POST", "/echo", r -> new HttpResponse(200, "OK", r.body(),
        "application/octet-stream", ""));
    route("GET", "/fail", r -> {
      throw new IllegalStateException("a bug in this handler");
    });
  }

  static HttpResponse dispatch(HttpRequest request) {
    Map<String, Handler> methods = ROUTES.get(request.target());
    if (methods == null) return HttpResponse.text(404, "Not Found", "Not found");
    Handler handler = methods.get(request.method());
    if (handler == null && request.method().equals("HEAD")) {
      handler = methods.get("GET");
    }
    if (handler != null) return handler.handle(request);
    var allowed = new TreeSet<>(methods.keySet());
    if (allowed.contains("GET")) allowed.add("HEAD");
    return new HttpResponse(405, "Method Not Allowed", new byte[0],
        "text/plain", String.join(", ", allowed));
  }

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 1 listening on " + listener.getLocalSocketAddress());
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
      dispatch(request).write(out, keep, request.method().equals("HEAD"));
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
