// Launcher for ConcurrentServer (v0.5) that adds a /stats route with the server's own counters.
// Leaves undone: at the limit the only answer is to hang up. Written for this edition.
// Usage: RunConcurrent [LIMIT] [PORT]
import java.util.concurrent.atomic.AtomicReference;

public class RunConcurrent {
  public static void main(String[] args) throws Exception {
    int limit = args.length > 0 ? Integer.parseInt(args[0]) : 2;
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    var running = new AtomicReference<ConcurrentServer>();
    var router = new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/stats", r -> {
          var s = running.get();
          return HttpResponse.text(200, "OK", "admitted=" + s.admitted()
              + " rejected=" + s.rejected() + " active=" + s.active());
        })
        .build();
    try (var server = new ConcurrentServer(port, router, limit)) {
      running.set(server);
      System.out.println("v0.5 listening on port " + server.port() + ", at most " + limit + " connections");
      server.run();
    }
  }
}
