import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;
/** Fail-fast, per-resource admission. No waiting queue. */
final class Bulkhead {
  private final Semaphore permits;
  private final AtomicLong rejected = new AtomicLong();
  Bulkhead(int capacity) {
    if (capacity <= 0) throw new IllegalArgumentException();
    permits = new Semaphore(capacity);
  }
  Router.Handler protect(Router.Handler delegate) {
    Objects.requireNonNull(delegate);
    return request -> {
      if (!permits.tryAcquire()) {
        rejected.incrementAndGet();
        return HttpResponse.text(503, "Service Unavailable", "Resource busy");
      }
      try {
        return delegate.handle(request);
      } finally {
        permits.release();
      }
    };
  }
  int available() { return permits.availablePermits(); }
  long rejected() { return rejected.get(); }
}
