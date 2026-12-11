import java.io.*;
import java.net.*;
/**
 * LoomServer v0.4: a frozen router, a boundary around application code, and main as the owner
 * of a ManagedServer. Leaves undone: it still serves one client at a time.
 * Written for this edition from the Chapter 4 listing; the final version is in source/.
 */
public final class LoomServer {
  static final int MAX_REQUESTS = 4;
  static final Router ROUTER = Router.defaults();

  static HttpResponse error(int code) {
    String reason = switch (code) {
      case 408 -> "Request Timeout";
      case 413 -> "Content Too Large";
      case 414 -> "URI Too Long";
      case 417 -> "Expectation Failed";
      case 431 -> "Request Header Fields Too Large";
      default -> "Bad Request";
    };
    // Empty error bodies also avoid sending content for malformed HEAD.
    return HttpResponse.text(code, reason, "");
  }

  static void handle(Socket socket) throws IOException { handle(socket, ROUTER); }

  /** The protocol loop of Step 2: a fresh two-second budget for each header and each body. */
  static void handle(Socket socket, Router router) throws IOException {
    FrameReader reader = FrameReader.socket(socket);
    var out = socket.getOutputStream();
    for (int i = 0; i < MAX_REQUESTS; i++) {
      HttpRequest request;
      try { request = HttpParser.read(reader); }
      catch (HttpParser.Error e) { error(e.status).write(out, false, false); return; }
      catch (FrameReader.TooLarge e) { error(431).write(out, false, false); return; }
      catch (EOFException e) { error(400).write(out, false, false); return; }
      catch (SocketTimeoutException e) { error(408).write(out, false, false); return; }
      if (request == null) return;
      boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS;
      boolean head = request.method().equals("HEAD");
      HttpResponse response;
      try { response = router.dispatch(request); }
      catch (RuntimeException e) {
        HttpResponse.text(500, "Internal Server Error", "").write(out, false, head);
        return;
      }
      response.write(out, keep, head);
      if (!keep) return;
    }
  }

  public static void main(String[] args) throws IOException {
    int port=args.length==0?8080:Integer.parseInt(args[0]);
    try (var server = new ManagedServer(port, ROUTER)) {
      System.out.println("LoomServer listening on port " + server.port());
      server.run();
    }
  }
}
