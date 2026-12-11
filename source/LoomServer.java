import java.io.*;
import java.net.*;
import java.util.Objects;
import java.util.function.BooleanSupplier;
/**
 * The blocking protocol loop shared by every thread-based server generation, and the CLI.
 * FINAL VERSION assembled for the revised edition from the Chapter 4 listing and the behaviour
 * described in sections 7.7 and 7.9 (shared connection deadline, stale-response suppression,
 * no keep-alive while draining). The manuscript does not list this version. Author review required.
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
  /** v0.4 to v0.6: a fresh two-second budget for each header and each body. */
  static void handle(Socket socket, Router router) throws IOException {
    serve(socket, router, null, () -> false);
  }
  /** v0.7 onward: one deadline for the whole connection; no keep-alive while draining. */
  static void handle(Socket socket, Router router, Deadline deadline, BooleanSupplier draining)
      throws IOException {
    serve(socket, router, Objects.requireNonNull(deadline), Objects.requireNonNull(draining));
  }
  private static void serve(Socket socket, Router router, Deadline deadline,
      BooleanSupplier draining) throws IOException {
    FrameReader reader = FrameReader.socket(socket);
    var out = socket.getOutputStream();
    for (int i = 0; i < MAX_REQUESTS; i++) {
      HttpRequest request;
      try { request = deadline == null ? HttpParser.read(reader) : HttpParser.read(reader, deadline); }
      catch (HttpParser.Error e) { error(e.status).write(out, false, false); return; }
      catch (FrameReader.TooLarge e) { error(431).write(out, false, false); return; }
      catch (EOFException e) { error(400).write(out, false, false); return; }
      catch (SocketTimeoutException e) { error(408).write(out, false, false); return; }
      if (request == null) return;
      boolean head = request.method().equals("HEAD");
      if (deadline != null) {
        if (deadline.remaining() == 0) { error(408).write(out, false, head); return; }
        request = request.withDeadline(deadline);
      }
      HttpResponse response;
      try { response = router.dispatch(request); }
      catch (RuntimeException e) {
        HttpResponse.text(500, "Internal Server Error", "").write(out, false, head);
        return;
      }
      // A handler cannot be preempted; a response that arrives after the budget is dropped.
      if (deadline != null && deadline.remaining() == 0) return;
      boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS && !draining.getAsBoolean();
      response.write(out, keep, head);
      if (!keep) return;
    }
  }
  /** The sequential accept loop of v0.1 to v0.3, kept as a regression harness. */
  static void serve(ServerSocket listener) throws IOException {
    while (!listener.isClosed()) {
      try (Socket client = listener.accept()) {
        try { handle(client); } catch (IOException e) { /* isolate client failure */ }
      } catch (SocketException e) { if (!listener.isClosed()) throw e; }
    }
  }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    int workers = args.length > 1 ? Integer.parseInt(args[1]) : 4;
    int queue = args.length > 2 ? Integer.parseInt(args[2]) : 16;
    try (var dashboard = new Dashboard();
         var server = new DeadlineServer(port, ResourceRoutes.create(dashboard),
             workers, queue, 2000, 10000)) {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        try { server.shutdownGracefully(3, 2); }
        catch (IOException | InterruptedException e) { /* best effort */ }
        finally { dashboard.close(); }
      }));
      System.out.println("LoomServer listening on port " + server.port());
      server.run();
    }
  }
}
