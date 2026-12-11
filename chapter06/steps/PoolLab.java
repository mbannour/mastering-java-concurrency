// Section 6.1: how ThreadPoolExecutor places eight tasks that never finish, with core size 2,
// maximum 4 and a queue of 3; then a Callable's result and a task's failure through a Future.
// Written for this edition.
import java.util.concurrent.*;

public class PoolLab {
  public static void main(String[] args) throws Exception {
    var release = new CountDownLatch(1);
    var ran = new CountDownLatch(7);
    var pool = new ThreadPoolExecutor(2, 4, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(3));
    try {
      for (int task = 1; task <= 8; task++) {
        int id = task;
        int workersBefore = pool.getPoolSize();
        try {
          pool.execute(() -> {
            try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            System.out.println("   task " + id + " ran on " + Thread.currentThread().getName());
            ran.countDown();
          });
        } catch (RejectedExecutionException e) {
          System.out.println("task " + id + ": REJECTED");
          continue;
        }
        String placed = pool.getPoolSize() > workersBefore ? "started a new worker" : "queued";
        System.out.println("task " + id + ": " + placed + "   (workers " + pool.getPoolSize()
            + ", queued " + pool.getQueue().size() + ")");
      }
      System.out.println("releasing the tasks:");
      release.countDown();
      ran.await();
      Future<Integer> answer = pool.submit(() -> 42);
      System.out.println("a Callable's result, through its Future: " + answer.get());
      Future<Integer> failing = pool.submit(() -> { throw new IllegalStateException("inside the task"); });
      try {
        failing.get();
      } catch (ExecutionException e) {
        System.out.println("a task's exception, through its Future: " + e.getCause());
      }
    } finally {
      pool.shutdown();
    }
  }
}
