// Step 2: the report route behind a Bulkhead of two permits, and a /limited route behind a
// TokenBucket of three tokens refilled at two a second. Leaves undone: every route still shares
// one worker pool and one queue. Written for this edition. Usage: Step2Bulkhead [PORT]
public class Step2Bulkhead {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    var reports = new Bulkhead(2);
    var rate = new TokenBucket(3, 2, System::nanoTime);
    var router = new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/report", reports.protect(Step1Starved::slowReport))
        .add("GET", "/limited", rate.protect(r -> HttpResponse.text(200, "OK", "Allowed")))
        .build();
    try (var server = new DeadlineServer(port, router, 3, 16, 2000, 10_000)) {
      System.out.println("v0.8 with a bulkhead and a token bucket, listening on port " + server.port());
      server.run();
    }
  }
}
