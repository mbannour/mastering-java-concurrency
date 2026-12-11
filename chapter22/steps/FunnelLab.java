// The limit the pool was quietly providing: 1000 virtual threads call one dependency (a 25 ms sleep),
// first with nothing in between, then through a Semaphore of eight. It counts the most callers inside
// the dependency at once; it does not model the dependency's failure under that load. Written for this edition.
import java.util.ArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

public class FunnelLab {
  static final int CALLERS = 1000;

  static int mostInside(Semaphore limit) throws InterruptedException {
    var inside = new AtomicInteger();
    var most = new AtomicInteger();
    var threads = new ArrayList<Thread>(CALLERS);
    for (int i = 0; i < CALLERS; i++) {
      threads.add(Thread.ofVirtual().start(() -> {
        try {
          if (limit != null) limit.acquire();
          try {
            most.accumulateAndGet(inside.incrementAndGet(), Math::max);
            try { Thread.sleep(25); } finally { inside.decrementAndGet(); }
          } finally { if (limit != null) limit.release(); }
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      }));
    }
    for (Thread thread : threads) thread.join();
    return most.get();
  }

  public static void main(String[] args) throws InterruptedException {
    System.out.printf("%-36smost callers inside the dependency at once: %d%n",
        CALLERS + " virtual threads, no limit:", mostInside(null));
    System.out.printf("%-36smost callers inside the dependency at once: %d%n",
        CALLERS + " virtual threads, Semaphore(8):", mostInside(new Semaphore(8)));
  }
}
