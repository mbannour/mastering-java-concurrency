// Deliberately insufficient: a server with only a health check. Slow and failing requests leave no trace.
// Launcher written for this edition; the manuscript's ObservableServer was not supplied. Author review required.
// Usage: java Step1Blind [port]
import java.io.IOException;

public class Step1Blind {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    var router = new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/fast", r -> HttpResponse.text(200, "OK", "fast"))
        .add("GET", "/slow", r -> slowDependency())
        .add("GET", "/buggy", r -> { throw new IllegalStateException("a bug in a handler"); })
        .build();
    try (var server = new DeadlineServer(port, router, 4, 16, 2000, 10000)) {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        try { server.shutdownGracefully(3, 2); }
        catch (IOException | InterruptedException e) { /* best effort */ }
      }));
      System.out.println("Step1Blind listening on port " + server.port());
      server.run();
    }
  }

  static HttpResponse slowDependency() {
    try {
      Thread.sleep(1200);
      return HttpResponse.text(200, "OK", "slow");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
  }
}
