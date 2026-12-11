// Reconstructed for this edition from Chapter 9 (Listing 9.1 is lines 28-51); not printed in full in the book. Author review required.
import java.util.concurrent.*;
import java.util.Objects;
/** A bounded executor with a resource permit acquired only by running work. */
final class AsyncWork implements AutoCloseable {
  private final ThreadPoolExecutor pool;
  private final Semaphore permits;
  AsyncWork(String name, int workers, int queue, int capacity) {
    if (workers <= 0 || queue <= 0 || capacity <= 0) throw new IllegalArgumentException();
    permits = new Semaphore(capacity);
    pool = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(queue), Thread.ofPlatform().name(name, 0)
        .inheritInheritableThreadLocals(false).factory(),
        new ThreadPoolExecutor.AbortPolicy());
  }
  int available() { return permits.availablePermits(); }
  <T> CompletableFuture<T> submit(Deadline deadline, Callable<T> operation) {
    var task = new Task<>(Objects.requireNonNull(deadline), Objects.requireNonNull(operation));
    try { pool.execute(task); }
    catch (RejectedExecutionException e) { task.result.completeExceptionally(e); }
    return task.result;
  }
  private final class Task<T> implements Runnable {
    final CompletableFuture<T> result = new CompletableFuture<>();
    private final Deadline deadline;
    private final Callable<T> operation;
    Task(Deadline deadline, Callable<T> operation) { this.deadline = deadline; this.operation = operation; }
    public void run() {
      if (result.isDone()) return;
      if (deadline.remaining()==0) {
        result.completeExceptionally(new TimeoutException()); return;
      }
      if (!permits.tryAcquire()) {
        result.completeExceptionally(new RejectedExecutionException("resource busy")); return;
      }
      T value = null; Throwable failure = null;
      try {
        if (result.isDone()) return;
        if (deadline.remaining()==0) throw new TimeoutException();
        value=operation.call();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt(); failure=e;
      } catch (Throwable e) { failure=e; }
      finally { permits.release(); }
      // Publish only after actual resource cleanup.
      if (failure==null) result.complete(value);
      else {
        result.completeExceptionally(failure);
        if (failure instanceof Error e) throw e;
      }
    }
  }
  @Override public void close() {
    for (Runnable pending : pool.shutdownNow())
      ((Task<?>) pending).result.completeExceptionally(new RejectedExecutionException("executor closed"));
  }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return pool.awaitTermination(time, unit);
  }
}
