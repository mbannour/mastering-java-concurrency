// Leaves undone: a limit on the slow dependency. The server of Chapter 7 with three workers and
// one route that asks a service taking 1.5 s; three reports take every worker and a health check
// waits in the queue. Written for this edition. Usage: Step1Starved [PORT]
public class Step1Starved {
  static HttpResponse slowReport(HttpRequest request) {
    try { Thread.sleep(1500); }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
    return HttpResponse.text(200, "OK", "Report");
  }

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    var router = new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/report", Step1Starved::slowReport)
        .build();
    try (var server = new DeadlineServer(port, router, 3, 16, 2000, 10_000)) {
      System.out.println("v0.7 with a slow route, three workers, listening on port " + server.port());
      server.run();
    }
  }
}
