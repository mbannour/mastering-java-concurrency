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
    return new Router.Builder().metrics(metrics)
        .add("GET", "/config", r -> RequestContext.within(config.snapshot(),
        () -> HttpResponse.text(200,"OK",RequestContext.current().describe())))
        .add("GET", "/metrics", r -> metrics.response())
        .add("POST", "/session/open", r -> sessions.handle(r, true))


          .add("POST", "/session/close", r -> sessions.handle(r, false))
          .add("GET", "/hello", r -> HttpResponse.text(200,"OK","Hello World"))
          .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
          .add("POST", "/echo", r -> new HttpResponse(200,"OK",r.body(),
          "application/octet-stream",""))
          .add("GET", "/report", reports.protect(r -> demo("Report")))
          .add("GET", "/search", search.protect(r -> demo("Search")))
          .add("GET", "/dashboard", dashboard::handle)
          .add("GET", "/limited", rate.protect(r -> HttpResponse.text(200,"OK","Allowed")))
          .build();
    }
    private static HttpResponse demo(String name) {
      try { Thread.sleep(250); }
      catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return HttpResponse.text(503,"Service Unavailable","Interrupted");
      }
      return HttpResponse.text(200,"OK",name);
    }
}
