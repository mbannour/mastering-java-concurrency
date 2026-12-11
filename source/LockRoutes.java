// Reconstructed for this edition from Chapter 13; not printed in full in the book. Author review required.
import java.util.concurrent.TimeUnit;
final class LockRoutes {
  private final ResourceRegistry slots = new ResourceRegistry(2);
  HttpResponse work(HttpRequest request) {
    long start = System.nanoTime();
    Deadline parent = request.deadline();
    Deadline d = parent == null ? Deadline.after(200, TimeUnit.MILLISECONDS)
        : new Deadline(parent.start(), Math.min(parent.budget(),
            start - parent.start() + 200_000_000L));
    try {
      if (!slots.acquire(d)) return busy();
      try {
        Thread.sleep(100);
        if (parent != null && parent.remaining() == 0) return busy();
        return HttpResponse.text(200, "OK", "Slot processed");
      } finally { slots.release(); }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return busy();
    }
  }
  HttpResponse stats() {
    return HttpResponse.text(200, "OK", slots.snapshot().toString());
  }
  private static HttpResponse busy() {
    return HttpResponse.text(503, "Service Unavailable", "Slot unavailable");
  }
}
