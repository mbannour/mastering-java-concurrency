import java.util.concurrent.atomic.LongAdder;
// Lines 5–28 are Listings 10.3 and 10.4; the rest was reconstructed for this edition. Author review required.
final class RequestMetrics {
  record Snapshot(long started, long active, long completed, long failed) {}
  private long started, active, completed, failed;
  private final LongAdder observations = new LongAdder();
  private synchronized void begin() { started++; active++; }
  private synchronized void finish(boolean failure) {
    active--;
    completed++;
    if (failure) failed++;
  }
  synchronized Snapshot snapshot() {
    return new Snapshot(started, active, completed, failed);
  }
  long observations() { return observations.sum(); }
  HttpResponse track(Router.Handler handler, HttpRequest request) {
    begin();
    boolean failure = true;
    try {
      observations.increment();
      HttpResponse response = handler.handle(request);
      failure = response.status() >= 500;
      return response;
    } finally {
      finish(failure);
    }
  }
  HttpResponse response() {
    Snapshot s = snapshot();
    return HttpResponse.text(200, "OK", "started=" + s.started()
        + "\nactive=" + s.active() + "\ncompleted=" + s.completed()
        + "\nfailed=" + s.failed() + "\nobservations=" + observations() + "\n");
  }
}
