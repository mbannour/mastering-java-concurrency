// What a waiting thread costs: 2,000 platform threads, then 2,000 and 100,000 virtual threads, each
// sleeping one second, with the JVM's platform-thread count taken while they sleep. It measures waiting
// only; it says nothing about computing. Written for this edition.
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;

public class ManyThreadsLab {
  record Outcome(double seconds, int platformThreads) {}

  static Outcome run(Thread.Builder builder, int count) throws InterruptedException {
    var sleeping = new CountDownLatch(count);
    var threads = new ArrayList<Thread>(count);
    long start = System.nanoTime();
    for (int i = 0; i < count; i++) {
      threads.add(builder.start(() -> {
        sleeping.countDown();
        try { Thread.sleep(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      }));
    }
    sleeping.await();
    int platform = ManagementFactory.getThreadMXBean().getThreadCount();
    for (Thread thread : threads) thread.join();
    return new Outcome((System.nanoTime() - start) / 1e9, platform);
  }

  static void report(int count, String kind, Outcome outcome) {
    System.out.printf("%,7d %-17s finished in %.1f s; platform threads in the JVM meanwhile: %,d%n",
        count, kind + " threads:", outcome.seconds(), outcome.platformThreads());
  }

  public static void main(String[] args) throws InterruptedException {
    report(2_000, "platform", run(Thread.ofPlatform(), 2_000));
    report(2_000, "virtual", run(Thread.ofVirtual(), 2_000));
    report(100_000, "virtual", run(Thread.ofVirtual(), 100_000));
  }
}
