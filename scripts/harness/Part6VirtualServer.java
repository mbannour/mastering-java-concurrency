// Recording harness for scripts/record-chapter22.sh, written for this edition.
// Until ResourceRoutes (Appendix G) is part of source/, VirtualServer.main serves only the Chapter 4
// routes. This launcher runs the same VirtualServer with the two Appendix G routes Chapter 22 calls:
// /health, and /report behind a Bulkhead(2) with ResourceRoutes' 250 ms simulated report.
// The recording script uses `java VirtualServer` instead as soon as ResourceRoutes is part of source/.
// Author review required.
public final class Part6VirtualServer {
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    int cap = args.length < 2 ? 128 : Integer.parseInt(args[1]);
    var reports = new Bulkhead(2);
    var router = new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/report", reports.protect(r -> report()))
        .build();
    try (var server = new VirtualServer(port, router, cap)) {
      System.out.println("VirtualServer listening on " + server.port());
      server.run();
    }
  }

  static HttpResponse report() {
    try { Thread.sleep(250); }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
    return HttpResponse.text(200, "OK", "Report");
  }
}
