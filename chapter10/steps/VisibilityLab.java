// Deliberately insufficient (first half): with a plain field the spinning worker has no promise
// that it will ever see main's write. The volatile half is the fix for one independent flag.
import java.util.concurrent.TimeUnit;

public class VisibilityLab {
  static boolean stop;
  static volatile boolean volatileStop;

  public static void main(String[] args) throws InterruptedException {
    Thread plain = Thread.ofPlatform().daemon().start(() -> { while (!stop) { } });
    observe("plain field:   ", plain, () -> stop = true);
    Thread withVolatile = Thread.ofPlatform().daemon().start(() -> { while (!volatileStop) { } });
    observe("volatile field:", withVolatile, () -> volatileStop = true);
  }

  static void observe(String label, Thread worker, Runnable writeStop) throws InterruptedException {
    Thread.sleep(1000);
    writeStop.run();
    long wrote = System.nanoTime();
    worker.join(3000);
    if (worker.isAlive()) {
      System.out.println(label + " main wrote stop = true; three seconds later the worker is STILL SPINNING");
    } else {
      long millis = Math.max(1, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - wrote));
      System.out.println(label + " main wrote stop = true; the worker stopped within " + millis + " ms");
    }
  }
}
