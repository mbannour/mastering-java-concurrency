// Section 7.2: a timed get gives up while the task carries on, and a cancelled Future reports
// itself done while the task is still inside its finally block. Written for this edition.
import java.util.concurrent.*;

public class FutureLab {
  public static void main(String[] args) throws Exception {
    var cleanedUp = new CountDownLatch(1);
    try (var pool = Executors.newSingleThreadExecutor()) {
      Future<?> report = pool.submit(() -> {
        try {
          Thread.sleep(10_000);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        } finally {
          long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(300);
          while (System.nanoTime() < end) Thread.onSpinWait();
          cleanedUp.countDown();
        }
      });
      try {
        report.get(200, TimeUnit.MILLISECONDS);
      } catch (TimeoutException e) {
        System.out.println("get(200 ms) timed out; the task is done: " + report.isDone());
      }
      System.out.println("cancel(true) returned " + report.cancel(true));
      System.out.println("   the Future is done: " + report.isDone()
          + "; the task has finished cleaning up: " + (cleanedUp.getCount() == 0));
      System.out.println("   half a second later, cleanup finished: "
          + cleanedUp.await(500, TimeUnit.MILLISECONDS));
    }
  }
}
