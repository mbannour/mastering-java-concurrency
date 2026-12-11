// Eight virtual threads each sleep 0.5 s while holding their own lock, first a monitor, then a
// ReentrantLock. Run it with -Djdk.virtualThreadScheduler.parallelism=2: on Java 21 the monitor pins
// the carrier, from Java 24 (JEP 491) it does not. Nothing here is contended; it shows pinning only,
// not the cost of holding a lock across slow work. Written for this edition.
import java.util.ArrayList;
import java.util.concurrent.locks.ReentrantLock;

public class PinningLab {
  static final int THREADS = 8;
  static final String[] WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight"};

  static double elapsed(Runnable body) throws InterruptedException {
    var threads = new ArrayList<Thread>();
    long start = System.nanoTime();
    for (int i = 0; i < THREADS; i++) threads.add(Thread.ofVirtual().start(body));
    for (Thread thread : threads) thread.join();
    return (System.nanoTime() - start) / 1e9;
  }

  static void sleepHalfSecond() {
    try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
  }

  public static void main(String[] args) throws InterruptedException {
    int carriers = Integer.getInteger("jdk.virtualThreadScheduler.parallelism",
        Runtime.getRuntime().availableProcessors());
    String count = carriers < WORDS.length ? WORDS[carriers] : String.valueOf(carriers);
    System.out.printf("Java %d, %s carrier threads, eight virtual threads sleeping 0.5 s while holding their own lock%n",
        Runtime.version().feature(), count);
    double monitor = elapsed(() -> {
      Object lock = new Object();
      synchronized (lock) { sleepHalfSecond(); }
    });
    System.out.printf("   inside synchronized:    %.1f s%n", monitor);
    double reentrant = elapsed(() -> {
      var lock = new ReentrantLock();
      lock.lock();
      try { sleepHalfSecond(); } finally { lock.unlock(); }
    });
    System.out.printf("   inside a ReentrantLock: %.1f s%n", reentrant);
  }
}
