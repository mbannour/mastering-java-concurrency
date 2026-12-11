// Section 6.4: shutdownNow() hands back the tasks that never ran, and their finally blocks never
// run. A counter stands in for open sockets: each task opens a resource when it is created and
// releases it in a finally block when it runs. Written for this edition.
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class ShutdownLab {
  static final AtomicInteger open = new AtomicInteger();

  static final class ResourceTask implements Runnable {
    private final CountDownLatch started;
    ResourceTask(CountDownLatch started) { this.started = started; open.incrementAndGet(); }
    @Override public void run() {
      try {
        started.countDown();
        new CountDownLatch(1).await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } finally {
        release();
      }
    }
    void release() { open.decrementAndGet(); }
  }

  public static void main(String[] args) throws Exception {
    var started = new CountDownLatch(1);
    var pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2));
    for (int i = 0; i < 3; i++) pool.execute(new ResourceTask(started));
    started.await();
    System.out.println("three tasks submitted: " + pool.getActiveCount() + " running, "
        + pool.getQueue().size() + " queued, " + open.get() + " resources open");
    var neverRan = pool.shutdownNow();
    if (!pool.awaitTermination(5, TimeUnit.SECONDS)) throw new IllegalStateException("running task ignored interruption");
    System.out.println("after shutdownNow(): " + neverRan.size() + " tasks handed back, "
        + open.get() + " resources still open");
    for (Runnable task : neverRan) ((ResourceTask) task).release();
    System.out.println("after releasing the tasks that never ran: " + open.get() + " resources open");
  }
}
