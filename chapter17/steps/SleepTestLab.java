// Deliberately broken (first test): it sleeps 50 ms and assumes the worker has acquired the permit by
// then. The worker needs 100 ms to get going, so a correct Semaphore fails the test. The second test
// waits for the worker's signal. Written for this edition from Chapter 17. Author review required.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class SleepTestLab {
  interface WaitForWorker { void await(CountDownLatch entered) throws Exception; }

  public static void main(String[] args) throws Exception {
    System.out.println("test that sleeps 50 ms, then checks:    "
        + secondAcquireIsRefused(entered -> Thread.sleep(50)));
    System.out.println("test that waits for the worker's signal: "
        + secondAcquireIsRefused(entered -> {
            if (!entered.await(5, TimeUnit.SECONDS)) throw new AssertionError("the worker never arrived");
          }));
  }

  static String secondAcquireIsRefused(WaitForWorker waitForWorker) throws Exception {
    var permits = new Semaphore(1);
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    Thread worker = Thread.ofPlatform().start(() -> {
      try {
        Thread.sleep(100);
        permits.acquire();
        entered.countDown();
        try { release.await(5, TimeUnit.SECONDS); } finally { permits.release(); }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    });
    try {
      waitForWorker.await(entered);
      if (permits.tryAcquire()) {
        permits.release();
        return "FAILED: the second acquire was not refused";
      }
      return "passed";
    } finally {
      release.countDown();
      worker.join(5000);
    }
  }
}
