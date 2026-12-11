// Deliberately insufficient (first half): three AtomicLongs never lose an update, yet nothing
// keeps started = active + completed true between them. RequestMetrics guards the rule with one monitor.
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

public class InvariantLab {
  static final int SNAPSHOTS = 1_000_000;
  static final int WRITERS = 2;
  static final HttpRequest REQUEST = new HttpRequest("GET", "/health", Map.of(), new byte[0], false);
  static final HttpResponse OK = HttpResponse.text(200, "OK", "UP");

  static final AtomicLong started = new AtomicLong();
  static final AtomicLong active = new AtomicLong();
  static final AtomicLong completed = new AtomicLong();

  static void serveWithAtomics() {
    started.incrementAndGet();
    active.incrementAndGet();
    active.decrementAndGet();
    completed.incrementAndGet();
  }

  static boolean atomicsAgree() {
    long s = started.get(), a = active.get(), c = completed.get();
    return s == a + c;
  }

  public static void main(String[] args) throws InterruptedException {
    long broken = race(InvariantLab::serveWithAtomics, InvariantLab::atomicsAgree);
    System.out.println("three AtomicLongs:  " + broken + " of " + SNAPSHOTS
        + " snapshots broke started = active + completed");
    long s = started.get(), a = active.get(), c = completed.get();
    System.out.println("afterwards, at rest:  started=" + s + " active=" + a + " completed=" + c
        + " (consistent: " + (s == a + c) + ")");

    var metrics = new RequestMetrics();
    long brokenWithMonitor = race(() -> metrics.track(request -> OK, REQUEST), () -> {
      var snapshot = metrics.snapshot();
      return snapshot.started() == snapshot.active() + snapshot.completed();
    });
    System.out.println("one monitor (RequestMetrics): " + brokenWithMonitor + " of " + SNAPSHOTS
        + " snapshots broke it");
  }

  static long race(Runnable serveOne, BooleanSupplier consistent) throws InterruptedException {
    var running = new CountDownLatch(WRITERS);
    var stop = new AtomicBoolean();
    Thread[] writers = new Thread[WRITERS];
    for (int i = 0; i < WRITERS; i++) {
      writers[i] = Thread.ofPlatform().start(() -> {
        running.countDown();
        while (!stop.get()) serveOne.run();
      });
    }
    running.await();
    long broken = 0;
    for (int i = 0; i < SNAPSHOTS; i++) if (!consistent.getAsBoolean()) broken++;
    stop.set(true);
    for (Thread writer : writers) writer.join();
    return broken;
  }
}
