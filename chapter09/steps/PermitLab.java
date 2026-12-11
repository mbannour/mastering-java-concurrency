// Section 9.3: a permit released when the future completes comes back while the work it guards is
// still running; AsyncWork returns it only when the operation has really ended.
// Written for this edition.
import java.util.concurrent.*;

public class PermitLab {
  public static void main(String[] args) throws Exception {
    System.out.println("permit released when the future completes:");
    var permits = new Semaphore(1);
    var started = new CountDownLatch(1);
    var finish = new CountDownLatch(1);
    try (var pool = Executors.newSingleThreadExecutor()) {
      permits.acquire();
      var future = CompletableFuture.supplyAsync(() -> {
        started.countDown();
        try { finish.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return "report";
      }, pool);
      future.whenComplete((value, failure) -> permits.release());
      started.await();
      future.cancel(true);
      System.out.println("  cancelled while the work is running; permits available: " + permits.availablePermits());
      finish.countDown();
    }

    System.out.println("AsyncWork, permit released when the work ends:");
    var work = new AsyncWork("permit-lab-", 1, 1, 1);
    var running = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var result = work.submit(Deadline.after(5, TimeUnit.SECONDS), () -> {
      running.countDown();
      release.await();
      return "report";
    });
    running.await();
    result.cancel(true);
    System.out.println("  cancelled while the work is running; permits available: " + work.available());
    release.countDown();
    work.close();
    if (!work.awaitTermination(5, TimeUnit.SECONDS)) throw new IllegalStateException("work did not end");
    System.out.println("  after the work has ended; permits available: " + work.available());
  }
}
