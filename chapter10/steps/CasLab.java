// Deliberately insufficient (first half): get() and incrementAndGet() are each atomic, but the
// limit check and the increment are two steps, so the bounded counter can pass its limit.
// The compare-and-set loop (Listing 10.6) writes only if what it decided on is still true,
// so it never passes the limit. How far the first half overshoots varies from run to run.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

public class CasLab {
  static final int LIMIT = 500;
  static final int RUNS = 200;
  static final int THREADS = 4;

  static boolean checkThenIncrement(AtomicInteger used) {
    if (used.get() >= LIMIT) return false;  // decide on what was read
    used.incrementAndGet();                 // write, whatever is there now
    return true;
  }

  static boolean casLoop(AtomicInteger used) {
    for (;;) {
      int now = used.get();
      if (now >= LIMIT) return false;  // decide on what was read
      if (used.compareAndSet(now, now + 1)) return true; // write only if still true
    }
  }

  public static void main(String[] args) throws InterruptedException {
    System.out.println("get() then incrementAndGet(), " + RUNS + " runs: highest count "
        + highest(CasLab::checkThenIncrement) + " (limit " + LIMIT + ")");
    System.out.println("compareAndSet loop, " + RUNS + " runs:  highest count "
        + highest(CasLab::casLoop) + " (limit " + LIMIT + ")");
  }

  static int highest(Predicate<AtomicInteger> reserve) throws InterruptedException {
    int highest = 0;
    for (int run = 0; run < RUNS; run++) {
      var used = new AtomicInteger();
      var start = new CountDownLatch(1);
      Thread[] threads = new Thread[THREADS];
      for (int t = 0; t < THREADS; t++) {
        threads[t] = Thread.ofPlatform().start(() -> {
          try { start.await(); } catch (InterruptedException e) { return; }
          while (reserve.test(used)) { }
        });
      }
      start.countDown();
      for (Thread thread : threads) thread.join();
      highest = Math.max(highest, used.get());
    }
    return highest;
  }
}
