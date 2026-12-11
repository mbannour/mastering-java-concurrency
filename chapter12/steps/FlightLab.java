// The cases a cache gets wrong, each made exact with a clock the program advances and a load held
// open by a latch: the TTL boundary, FIFO eviction, invalidation during a load and a failed load.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class FlightLab {
  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }

  public static void main(String[] args) throws Exception {
    var time = new AtomicLong();
    var loadsOfA = new AtomicInteger();
    var cache = new ReportCache<String, String>(2, 2, 100, time::get);
    cache.get("a", budget(), () -> "A" + loadsOfA.incrementAndGet());
    time.set(99);
    System.out.println("t=99,  ttl 100: " + cache.get("a", budget(), () -> "A" + loadsOfA.incrementAndGet())
        + " (still fresh)");
    time.set(100);
    System.out.println("t=100, ttl 100: " + cache.get("a", budget(), () -> "A" + loadsOfA.incrementAndGet())
        + " (expired, loaded again)");

    cache.get("b", budget(), () -> "B");
    cache.get("c", budget(), () -> "C");
    System.out.println("capacity 2, after loading b and c: " + cache.stats());
    System.out.println("a is loaded again: " + cache.get("a", budget(), () -> "A" + loadsOfA.incrementAndGet())
        + " (the oldest entry was evicted)");

    invalidationDuringLoad();
    failedLoad();
  }

  static void invalidationDuringLoad() throws Exception {
    var cache = new ReportCache<String, String>(2, 2, 100, () -> 0L);
    var loading = new CountDownLatch(1);
    var finish = new CountDownLatch(1);
    Thread owner = Thread.ofPlatform().start(() -> {
      try {
        cache.get("k", budget(), () -> {
          loading.countDown();
          finish.await();
          return "old value";
        });
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
    });
    loading.await();
    cache.invalidate("k");
    finish.countDown();
    owner.join();
    System.out.println("k invalidated while its load was running; the next get returns: "
        + cache.get("k", budget(), () -> "new value"));
  }

  static void failedLoad() throws Exception {
    var cache = new ReportCache<String, String>(2, 2, 100, () -> 0L);
    try {
      cache.get("x", budget(), () -> { throw new IllegalStateException("backend down"); });
    } catch (IllegalStateException e) {
      System.out.println("a failed load reaches the caller: " + e.getMessage());
    }
    System.out.println("and is not cached; the next get returns: " + cache.get("x", budget(), () -> "recovered"));
  }
}
