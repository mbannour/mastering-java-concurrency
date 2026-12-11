// Section 9.1: thenApply, thenCompose, thenCombine and allOf on futures this program completes by
// hand, the thread each kind of callback runs on, and what a failure does to the graph.
// Written for this edition.
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public class ComposeLab {
  static String describe(Thread thread) {
    if (thread.getName().startsWith("ForkJoinPool.commonPool-worker")) return "a common-pool worker";
    if (thread.getName().equals("my-executor")) return "my-executor";
    return "a new thread (the common pool is too small here)";
  }

  public static void main(String[] args) throws Exception {
    var a = new CompletableFuture<Integer>();
    var b = new CompletableFuture<Integer>();
    var mapped = a.thenApply(x -> x + 1);
    var flat = a.thenCompose(x -> CompletableFuture.completedFuture(x * 2));
    var combined = a.thenCombine(b, Integer::sum);
    var all = CompletableFuture.allOf(a, b);
    a.complete(3);
    System.out.println("a = 3:  thenApply -> " + mapped.join() + ", thenCompose -> " + flat.join()
        + ", thenCombine done: " + combined.isDone() + ", allOf done: " + all.isDone());
    b.complete(5);
    System.out.println("b = 5:  thenCombine -> " + combined.join() + ", allOf done: " + all.isDone());

    var applyThread = new AtomicReference<Thread>();
    var pending = new CompletableFuture<Integer>();
    var applied = pending.thenApply(x -> { applyThread.set(Thread.currentThread()); return x; });
    pending.complete(1);
    applied.join();
    System.out.println("thenApply ran on:            " + applyThread.get().getName());

    var asyncThread = new AtomicReference<Thread>();
    CompletableFuture.completedFuture(1).thenApplyAsync(x -> { asyncThread.set(Thread.currentThread()); return x; }).join();
    System.out.println("thenApplyAsync ran on:       " + describe(asyncThread.get()));

    try (var mine = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("my-executor").factory())) {
      var mineThread = new AtomicReference<Thread>();
      CompletableFuture.completedFuture(1)
          .thenApplyAsync(x -> { mineThread.set(Thread.currentThread()); return x; }, mine).join();
      System.out.println("thenApplyAsync(f, mine) on:  " + describe(mineThread.get()));
    }

    var failing = new CompletableFuture<Integer>();
    var sibling = new CompletableFuture<Integer>();
    var failedMap = failing.thenApply(x -> x + 1);
    var failedCombine = failing.thenCombine(sibling, Integer::sum);
    var fallback = failing.exceptionally(e -> -1);
    failing.completeExceptionally(new IllegalStateException("a failed"));
    System.out.println("a fails: thenApply failed too: " + failedMap.isCompletedExceptionally()
        + ", thenCombine done: " + failedCombine.isDone() + ", sibling cancelled: "
        + sibling.isCancelled() + ", exceptionally -> " + fallback.join());
  }
}
