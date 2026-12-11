// Launcher for DeadlineServer (v0.7) with one worker, a queue age limit given on the command line
// and a /stats route. Leaves undone: one slow dependency can still occupy every worker.
// Written for this edition. Usage: RunDeadline [QUEUE_MILLIS] [PORT]
import java.util.concurrent.atomic.AtomicReference;

public class RunDeadline {
  public static void main(String[] args) throws Exception {
    long queueMillis = args.length > 0 ? Long.parseLong(args[0]) : 1000;
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    var running = new AtomicReference<DeadlineServer>();
    var router = new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/stats", r -> {
          var s = running.get();
          return HttpResponse.text(200, "OK", "expired=" + s.expired() + " rejected=" + s.rejected());
        })
        .build();
    try (var server = new DeadlineServer(port, router, 1, 16, queueMillis, 10_000)) {
      running.set(server);
      System.out.println("v0.7 listening on port " + server.port() + ", one worker, queue age limit "
          + queueMillis + " ms");
      server.run();
    }
  }
}
