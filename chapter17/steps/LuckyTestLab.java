// Deliberately insufficient (first two tests): Chapter 10's check-then-act registry, tested sequentially
// and by stress, mostly passes. The third test holds two threads between the check and the act with a
// barrier and catches the bug every time. Written for this edition from Chapter 17. Author review required.
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class LuckyTestLab {
  static final int CAPACITY = 100, RUNS = 20;

  /** Chapter 10's broken registry: every call on the set is atomic, the size check and the add are not. */
  static final class LuckyRegistry {
    private final Set<String> keys = ConcurrentHashMap.newKeySet();
    /** The test seam: runs between the check and the act. Does nothing in production. */
    volatile Runnable betweenCheckAndAct = () -> { };

    boolean open(String key) {
      if (keys.size() >= CAPACITY) return false;
      betweenCheckAndAct.run();
      return keys.add(key);
    }

    int size() { return keys.size(); }
  }

  public static void main(String[] args) throws Exception {
    System.out.println("sequential test:                     noticed the bug in "
        + noticed(LuckyTestLab::sequentialTestFails) + " of " + RUNS + " runs");
    System.out.println("stress test, 4 threads x 50 opens:   noticed the bug in "
        + noticed(LuckyTestLab::stressTestFails) + " of " + RUNS + " runs");
    System.out.println("two threads held at a barrier:       noticed the bug in "
        + noticed(LuckyTestLab::barrierTestFails) + " of " + RUNS + " runs");
  }

  interface Test { boolean fails() throws Exception; }

  static int noticed(Test test) throws Exception {
    int failures = 0;
    for (int run = 0; run < RUNS; run++) if (test.fails()) failures++;
    return failures;
  }

  static boolean sequentialTestFails() {
    var registry = new LuckyRegistry();
    for (int t = 0; t < 4; t++)
      for (int i = 0; i < 50; i++) registry.open(t + "-" + i);
    return registry.size() > CAPACITY;
  }

  static boolean stressTestFails() throws Exception {
    var registry = new LuckyRegistry();
    var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(4)) {
      Future<?>[] workers = new Future<?>[4];
      for (int t = 0; t < 4; t++) {
        int thread = t;
        workers[t] = pool.submit(() -> {
          start.await();
          for (int i = 0; i < 50; i++) registry.open(thread + "-" + i);
          return null;
        });
      }
      start.countDown();
      for (var worker : workers) worker.get(10, TimeUnit.SECONDS);
    }
    return registry.size() > CAPACITY;
  }

  static boolean barrierTestFails() throws Exception {
    var registry = new LuckyRegistry();
    for (int i = 0; i < CAPACITY - 1; i++) registry.open("filler-" + i);
    var bothChecked = new CyclicBarrier(2);
    registry.betweenCheckAndAct = () -> {
      try { bothChecked.await(3, TimeUnit.SECONDS); }
      catch (Exception e) { throw new IllegalStateException("the other thread never arrived", e); }
    };
    try (var pool = Executors.newFixedThreadPool(2)) {
      var alice = pool.submit(() -> registry.open("alice"));
      var bob = pool.submit(() -> registry.open("bob"));
      alice.get(5, TimeUnit.SECONDS);
      bob.get(5, TimeUnit.SECONDS);
    }
    return registry.size() > CAPACITY;
  }
}
