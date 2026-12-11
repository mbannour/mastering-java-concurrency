// The same two tasks through RequestScope.fetch (source/), in three situations: both succeed, one fails
// after 10 ms, and both are too slow for a 300 ms budget. After each fetch it counts children still
// running and children that were interrupted. Children here cooperate with interruption; one that
// ignores it would hold fetch open past its deadline. A silent first run keeps class loading out of
// the timings. Written for this edition.
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class ScopeLab {
  static final AtomicInteger running = new AtomicInteger();
  static final AtomicInteger interrupted = new AtomicInteger();

  static Callable<String> child(long millis, String value, boolean fails) {
    return () -> {
      running.incrementAndGet();
      try {
        Thread.sleep(millis);
        if (fails) throw new IllegalStateException(value);
        return value;
      } catch (InterruptedException e) {
        interrupted.incrementAndGet();
        throw e;
      } finally { running.decrementAndGet(); }
    };
  }

  static void run(String label, Callable<String> profile, Callable<String> activity, long budgetMillis) {
    running.set(0);
    interrupted.set(0);
    long start = System.nanoTime();
    String outcome;
    try {
      var pair = RequestScope.fetch(profile, activity, Deadline.after(budgetMillis, TimeUnit.MILLISECONDS));
      outcome = pair.profile() + " | " + pair.activity();
    } catch (ExecutionException e) {
      outcome = "failed: " + e.getCause().getMessage();
    } catch (TimeoutException e) {
      outcome = "timed out";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      outcome = "interrupted";
    }
    if (label == null) return;
    System.out.printf("%-31s%s after %.1f s; children still running: %d, interrupted: %d%n",
        label, outcome, (System.nanoTime() - start) / 1e9, running.get(), interrupted.get());
  }

  public static void main(String[] args) {
    run(null, () -> "warm-up", () -> "warm-up", 2000);
    run("both succeed (80 and 120 ms):",
        child(80, "Profile", false), child(120, "Activity", false), 2000);
    run("one fails after 10 ms:",
        child(2000, "Profile", false), child(10, "Activity service down", true), 2000);
    run("both need 2 s, budget 300 ms:",
        child(2000, "Profile", false), child(2000, "Activity", false), 300);
  }
}
