// Deliberately insufficient: two tasks on an ordinary executor, a two-second profile and an activity that
// fails after 10 ms. Waiting in submission order learns of the failure late; checking the failing task
// first answers at once and leaves an orphan running to its end. Nothing here cancels anything.
// Written for this edition.
import java.util.concurrent.*;

public class OrphanLab {
  static double since(long start) { return (System.nanoTime() - start) / 1e9; }

  public static void main(String[] args) throws Exception {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      long start = System.nanoTime();
      var failedAt = new CompletableFuture<Double>();
      Future<String> profile = executor.submit(() -> { Thread.sleep(2000); return "Profile"; });
      Future<String> activity = executor.submit(() -> {
        Thread.sleep(10);
        failedAt.complete(since(start));
        throw new IllegalStateException("Activity service down");
      });
      try {
        profile.get();
        activity.get();
      } catch (ExecutionException e) {
        System.out.printf("get() in submission order: the failure at %.2f s reached the parent after %.1f s%n",
            failedAt.get(), since(start));
      }
    }

    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      long start = System.nanoTime();
      var profileEnded = new CompletableFuture<Double>();
      Future<String> profile = executor.submit(() -> {
        Thread.sleep(2000);
        profileEnded.complete(since(start));
        return "Profile";
      });
      Future<String> activity = executor.submit(() -> {
        Thread.sleep(10);
        throw new IllegalStateException("Activity service down");
      });
      try {
        activity.get();
        profile.get();
      } catch (ExecutionException e) {
        System.out.printf("get() on the failing task first: the parent gives up after %.1f s%n", since(start));
      }
      System.out.println("  the request is over; its other task is still running: " + !profile.isDone());
      System.out.printf("  it ran to its end, %.1f s after the request began, and its result was thrown away%n",
          profileEnded.get());
    }
  }
}
