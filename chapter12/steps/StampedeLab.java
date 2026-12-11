// Deliberately insufficient (first strategy): get, load, put on a ConcurrentHashMap is three atomic
// operations, not one, so fifty simultaneous misses produce the report fifty times. computeIfAbsent
// and ReportCache each produce it once; Step 2 explains why the cache does not use computeIfAbsent.
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class StampedeLab {
  static final int CLIENTS = 50;
  static final String KEY = "report";

  interface Strategy { String get(String key) throws Exception; }

  public static void main(String[] args) throws Exception {
    var produced = new AtomicInteger();
    Map<String, String> plain = new ConcurrentHashMap<>();
    run("get, load, put:", produced, key -> {
      String report = plain.get(key);
      if (report == null) {
        report = produce(produced);
        plain.put(key, report);
      }
      return report;
    });

    Map<String, String> computed = new ConcurrentHashMap<>();
    run("computeIfAbsent:", produced, key -> computed.computeIfAbsent(key, k -> produce(produced)));

    var cache = new ReportCache<String, String>(16, 2, TimeUnit.SECONDS.toNanos(5), System::nanoTime);
    run("ReportCache:", produced, key -> cache.get(key, Deadline.after(5, TimeUnit.SECONDS),
        () -> produce(produced)));
    System.out.println(cache.stats());
  }

  static String produce(AtomicInteger produced) {
    produced.incrementAndGet();
    try {
      Thread.sleep(100);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return "the report";
  }

  static void run(String label, AtomicInteger produced, Strategy strategy) throws Exception {
    produced.set(0);
    var started = new AtomicLong();
    var together = new CyclicBarrier(CLIENTS, () -> started.set(System.nanoTime()));
    var failures = new AtomicInteger();
    Thread[] clients = new Thread[CLIENTS];
    for (int i = 0; i < CLIENTS; i++) {
      clients[i] = Thread.ofPlatform().start(() -> {
        try {
          together.await();
          if (!"the report".equals(strategy.get(KEY))) failures.incrementAndGet();
        } catch (Exception e) {
          failures.incrementAndGet();
        }
      });
    }
    for (Thread client : clients) client.join();
    long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started.get());
    System.out.printf("%-17s the report was produced %2d times for %d clients (%d ms)%s%n", label,
        produced.get(), CLIENTS, millis, failures.get() == 0 ? "" : ", " + failures.get() + " failed");
  }
}
