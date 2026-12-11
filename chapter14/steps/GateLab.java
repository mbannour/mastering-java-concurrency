// AdmissionGate, a counting synchronizer on AbstractQueuedSynchronizer: two places, a timed refusal,
// a release that lets the next caller in, over-release detection, and the capacity invariant
// under eight virtual threads. The peak inside is reported, not asserted to be two.
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class GateLab {
  static final int THREADS = 8, PASSES = 10_000;

  public static void main(String[] args) throws Exception {
    var gate = new AdmissionGate(2);
    boolean first = gate.acquire(Deadline.after(1, TimeUnit.SECONDS));
    boolean second = gate.acquire(Deadline.after(1, TimeUnit.SECONDS));
    System.out.println("first acquire:  " + first + ", second: " + second + ", available " + gate.available());

    long start = System.nanoTime();
    boolean third = gate.acquire(Deadline.after(100, TimeUnit.MILLISECONDS));
    long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    System.out.println("third, with 100 ms to wait: " + third + " after about " + Math.round(millis / 10.0) * 10 + " ms");

    gate.release();
    System.out.println("after one release, third: " + gate.acquire(Deadline.after(100, TimeUnit.MILLISECONDS)));

    gate.release();
    gate.release();
    try {
      gate.release();
      System.out.println("a release too many: accepted");
    } catch (IllegalStateException e) {
      System.out.println("a release too many: IllegalStateException: " + e.getMessage());
    }

    var inside = new AtomicInteger();
    var most = new AtomicInteger();
    var workers = new ArrayList<Future<?>>();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int t = 0; t < THREADS; t++) {
        workers.add(executor.submit(() -> {
          for (int i = 0; i < PASSES; i++) {
            if (!gate.acquire(Deadline.after(10, TimeUnit.SECONDS))) throw new IllegalStateException("timed out");
            try {
              most.accumulateAndGet(inside.incrementAndGet(), Math::max);
            } finally {
              inside.decrementAndGet();
              gate.release();
            }
          }
          return null;
        }));
      }
    }
    for (var worker : workers) worker.get();
    System.out.println(THREADS + " threads x " + PASSES + " passes: most inside at once " + most.get()
        + ", available afterwards " + gate.available());
  }
}
