// Deliberately broken (first half): a task waits for a second task queued to its own one-worker pool.
// No lock is involved, so the deadlock detector has nothing to report. Written for this edition from
// Chapter 15. Author review required.
import java.lang.management.ManagementFactory;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

public class StarvedPoolLab {
  public static void main(String[] args) throws Exception {
    var innerStarted = new AtomicBoolean();
    var outerWaiting = new CountDownLatch(1);
    try (var pool = Executors.newSingleThreadExecutor()) {
      var outer = pool.submit(() -> {
        var inner = pool.submit(() -> { innerStarted.set(true); return 42; });
        outerWaiting.countDown();
        try {
          return "returned " + inner.get(500, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
          return "waited 500 ms for inner and gave up; inner had started: " + innerStarted.get();
        }
      });
      if (!outerWaiting.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("outer never ran");
      String detector = ManagementFactory.getThreadMXBean().findDeadlockedThreads() == null ? "nothing" : "a cycle";
      System.out.println("outer " + outer.get(3, TimeUnit.SECONDS) + "; deadlock detector reports: " + detector);
    }
    try (var pool = Executors.newFixedThreadPool(2)) {
      System.out.println("with a second worker: inner " + outerAndInner(pool));
    }
  }

  static String outerAndInner(ExecutorService pool) throws Exception {
    var outer = pool.submit(() -> "returned " + pool.submit(() -> 42).get(500, TimeUnit.MILLISECONDS));
    return outer.get(3, TimeUnit.SECONDS);
  }
}
