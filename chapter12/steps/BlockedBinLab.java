// Observation of OpenJDK's ConcurrentHashMap, not an API promise: while computeIfAbsent runs a slow
// function, a put of a different key that falls in the same bin waits for it. Both keys are given
// the same hash code to place them in one bin. A slow load does not belong inside computeIfAbsent.
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class BlockedBinLab {
  record SameBin(String name) {
    @Override public int hashCode() { return 42; }
  }

  public static void main(String[] args) throws InterruptedException {
    var map = new ConcurrentHashMap<SameBin, String>();
    var computing = new CountDownLatch(1);
    Thread slow = Thread.ofPlatform().start(() -> map.computeIfAbsent(new SameBin("slow"), key -> {
      computing.countDown();
      try {
        Thread.sleep(500);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      return "slow value";
    }));
    computing.await();
    long start = System.nanoTime();
    map.put(new SameBin("fast"), "fast value");
    long waited = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    slow.join();
    System.out.println("put of a different key in the same bin waited " + waited
        + " ms for the slow function of another key");
  }
}
