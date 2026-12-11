import java.util.concurrent.TimeUnit;
/**
 * The route table of the final blocking server: every endpoint introduced in Chapters 4 to 15.
 * FINAL VERSION assembled for the revised edition. The manuscript lists this class up to
 * Chapter 11 and describes the later routes in prose (12.9, 13.8, 14 and 15). Author review required.
 */
final class ResourceRoutes {
  private ResourceRoutes() {}
  static Router create(Dashboard dashboard) {
    return create(dashboard, new RequestMetrics(), new SessionRegistry(64));
  }
  static Router create(Dashboard dashboard, RequestMetrics metrics, SessionRegistry sessions) {
    return create(dashboard, metrics, sessions, LiveConfig.defaults());
  }
  static Router create(Dashboard dashboard, RequestMetrics metrics, SessionRegistry sessions,
      LiveConfig config) {
    var reports = new Bulkhead(2);
    var search = new Bulkhead(3);
    var rate = new TokenBucket(5, 2, System::nanoTime);
    var cached = new CacheRoutes();
    var locks = new LockRoutes();
    var gate = new AdmissionGate(2);
    var ledger = new OrderedLedger();
    return new Router.Builder().metrics(metrics)
        .add("GET", "/config", r -> RequestContext.within(config.snapshot(),
          () -> HttpResponse.text(200, "OK", RequestContext.current().describe())))
        .add("GET", "/metrics", r -> metrics.response())
        .add("POST", "/session/open", r -> sessions.handle(r, true))
        .add("POST", "/session/close", r -> sessions.handle(r, false))
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("POST", "/echo", r -> new HttpResponse(200, "OK", r.body(),
            "application/octet-stream", ""))
        .add("GET", "/report", reports.protect(r -> demo("Report")))
        .add("GET", "/search", search.protect(r -> demo("Search")))
        .add("GET", "/dashboard", dashboard::handle)
        .add("GET", "/limited", rate.protect(r -> HttpResponse.text(200, "OK", "Allowed")))
        .add("GET", "/cached-report", r -> cached.report(r, config.snapshot()))
        .add("GET", "/cache-stats", r -> cached.stats())
        .add("GET", "/slot-work", locks::work)
        .add("GET", "/slot-stats", r -> locks.stats())
        .add("GET", "/gate-work", r -> gateWork(gate, r))
        .add("GET", "/gate-stats", r -> HttpResponse.text(200, "OK", "available=" + gate.available()))
        .add("GET", "/ledger", r -> HttpResponse.text(200, "OK", ledger.snapshot().toString()))
        .add("POST", "/ledger/forward", r -> transfer(ledger, 0, 1))
        .add("POST", "/ledger/reverse", r -> transfer(ledger, 1, 0))
        .build();
  }
  private static HttpResponse demo(String name) {
    try { Thread.sleep(250); }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
    return HttpResponse.text(200, "OK", name);
  }
  private static HttpResponse gateWork(AdmissionGate gate, HttpRequest request) {
    try {
      if (!gate.acquire(Deadline.after(200, TimeUnit.MILLISECONDS)))
        return HttpResponse.text(503, "Service Unavailable", "Gate unavailable");
      try {
        Thread.sleep(100);
        return HttpResponse.text(200, "OK", "Gate processed");
      } finally { gate.release(); }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
  }
  private static HttpResponse transfer(OrderedLedger ledger, int from, int to) {
    try {
      return ledger.transfer(from, to, 1, Deadline.after(200, TimeUnit.MILLISECONDS))
          ? HttpResponse.text(200, "OK", "Transferred")
          : HttpResponse.text(503, "Service Unavailable", "Transfer unavailable");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
  }
}
