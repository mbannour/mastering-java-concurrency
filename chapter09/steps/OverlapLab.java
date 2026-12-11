// The opening experiment of Chapter 9: two independent calls of 300 and 500 ms, in sequence and
// overlapped with the Futures of Chapter 6. Leaves undone: a Future cannot say what happens when
// its answer arrives, so a fast failure is noticed only in source order. Written for this edition.
import java.util.concurrent.*;

public class OverlapLab {
  static String call(String name, long millis) throws InterruptedException {
    Thread.sleep(millis);
    return name;
  }
  static String failAfter(long millis) throws InterruptedException {
    Thread.sleep(millis);
    throw new IllegalStateException("activity unavailable");
  }
  static long millisSince(long start) { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }

  public static void main(String[] args) throws Exception {
    long start = System.nanoTime();
    String sequential = call("profile", 300) + " + " + call("activity", 500);
    System.out.println("one after the other: " + sequential + " after " + millisSince(start) + " ms");

    try (var pool = Executors.newFixedThreadPool(2)) {
      start = System.nanoTime();
      Future<String> profile = pool.submit(() -> call("profile", 300));
      Future<String> activity = pool.submit(() -> call("activity", 500));
      String overlapped = profile.get() + " + " + activity.get();
      System.out.println("two Futures:         " + overlapped + " after " + millisSince(start) + " ms");

      start = System.nanoTime();
      Future<String> slow = pool.submit(() -> call("profile", 500));
      Future<String> failing = pool.submit(() -> failAfter(50));
      try {
        slow.get();
        failing.get();
      } catch (ExecutionException e) {
        System.out.println("activity failed after 50 ms; get() in order reported it after "
            + millisSince(start) + " ms");
      }
    }
  }
}
