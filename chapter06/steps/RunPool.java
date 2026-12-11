// Launcher for PoolServer (v0.6) that adds a /stats route with the server's own counters.
// Leaves undone: a queued connection can outwait its client, and close() has one speed.
// Written for this edition. Usage: RunPool [WORKERS] [QUEUE] [PORT]
import java.util.concurrent.atomic.AtomicReference;

public class RunPool {
  public static void main(String[] args) throws Exception {
    int workers = args.length > 0 ? Integer.parseInt(args[0]) : 2;
    int queue = args.length > 1 ? Integer.parseInt(args[1]) : 2;
    int port = args.length > 2 ? Integer.parseInt(args[2]) : 8080;
    var running = new AtomicReference<PoolServer>();
    var router = new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/stats", r -> {
          var s = running.get();
          return HttpResponse.text(200, "OK", "owned=" + s.owned()
              + " queued=" + s.queued() + " rejected=" + s.rejected());
        })
        .build();
    try (var server = new PoolServer(port, router, workers, queue)) {
      running.set(server);
      System.out.println("v0.6 listening on port " + server.port() + " with " + workers
          + " workers and " + queue + " queue slots");
      server.run();
    }
  }
}
