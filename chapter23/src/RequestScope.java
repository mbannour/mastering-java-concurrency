// Reconstructed for this edition from Chapter 23 (Listing 23.1 is lines 9-31); not printed in full in the book. Author review required.
import java.util.concurrent.*;
final class RequestScope {
  record Pair(String profile, String activity) {}
  private record Result(int index, String value) {}
  static Pair fetch(Callable<String> profile, Callable<String> activity,
      Deadline deadline)
      throws InterruptedException, ExecutionException, TimeoutException {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var done = new ExecutorCompletionService<Result>(executor);
      Future<Result> a = null, b = null;
      try {
        if (deadline.remaining() == 0) throw new TimeoutException();
        a = done.submit(() -> new Result(0, profile.call()));
        b = done.submit(() -> new Result(1, activity.call()));
        String[] values = new String[2];
        for (int i = 0; i < 2; i++) {
          long left = deadline.remaining();
          if (left == 0) throw new TimeoutException();
          var next = done.poll(left, TimeUnit.NANOSECONDS);
          if (next == null) throw new TimeoutException();
          var result = next.get();
          values[result.index()] = result.value();
        }
        if (deadline.remaining() == 0) throw new TimeoutException();
        return new Pair(values[0], values[1]);
      } finally {
        if (a != null) a.cancel(true);
        if (b != null) b.cancel(true);
      }
    } // close waits for actual termination, even after cancellation
  }
}
