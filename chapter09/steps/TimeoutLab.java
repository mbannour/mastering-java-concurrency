// Section 9.2: orTimeout and cancel(true) end a CompletableFuture, not the work behind it.
// The work is a 400 ms sleep that records whether it was interrupted. Written for this edition.
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class TimeoutLab {
  record Work(CountDownLatch ended, AtomicBoolean interrupted) {
    Work() { this(new CountDownLatch(1), new AtomicBoolean()); }
    String run() {
      try { Thread.sleep(400); }
      catch (InterruptedException e) { interrupted.set(true); Thread.currentThread().interrupt(); }
      finally { ended.countDown(); }
      return "done";
    }
  }

  static String outcome(CompletableFuture<String> future) {
    try { future.join(); return "a result"; }
    catch (CancellationException e) { return e.getClass().getSimpleName(); }
    catch (CompletionException e) { return e.getCause().getClass().getSimpleName(); }
  }

  static void report(String label, CompletableFuture<String> future, Work work) throws InterruptedException {
    System.out.println(label + "the future ended with " + outcome(future) + "; the work had ended: "
        + (work.ended().getCount() == 0));
    work.ended().await();
    System.out.println("     the work ran to its end; it was interrupted: " + work.interrupted().get());
  }

  public static void main(String[] args) throws Exception {
    try (var pool = Executors.newFixedThreadPool(2)) {
      var first = new Work();
      var timed = CompletableFuture.supplyAsync(first::run, pool).orTimeout(100, TimeUnit.MILLISECONDS);
      report("orTimeout(100 ms): ", timed, first);

      var second = new Work();
      var cancelled = CompletableFuture.supplyAsync(second::run, pool);
      Thread.sleep(100);
      cancelled.cancel(true);
      report("cancel(true):      ", cancelled, second);
    }
  }
}
