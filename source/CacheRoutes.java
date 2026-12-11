// Reconstructed for this edition from Chapter 12; not printed in full in the book. Author review required.
import java.util.concurrent.*;
final class CacheRoutes {
  private final ReportCache<Long,HttpResponse> cache = new ReportCache<>(
      16, 2, TimeUnit.SECONDS.toNanos(5), System::nanoTime);
  HttpResponse report(HttpRequest request, LiveConfig.Snapshot config) {
    Deadline deadline = request.deadline() == null
        ? Deadline.after(2, TimeUnit.SECONDS) : request.deadline();
    try {
      var response = cache.get(config.version(), deadline, () -> {
        Thread.sleep(100);
        return HttpResponse.text(200, "OK", "Report version " + config.version());
      });
      if (deadline.remaining() == 0) throw new TimeoutException();
      return response;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return unavailable();
    } catch (Exception e) { return unavailable(); }
  }
  private HttpResponse unavailable() {
    return HttpResponse.text(503, "Service Unavailable", "Report unavailable");
  }
  HttpResponse stats() { return HttpResponse.text(200, "OK", cache.stats().toString()); }
}
