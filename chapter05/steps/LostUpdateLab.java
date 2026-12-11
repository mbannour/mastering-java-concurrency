// Section 5.3: count++ is read, add, write. Three experiments: leave the interleaving to chance,
// force it with a barrier, and repair it with incrementAndGet. Written for this edition.
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;

public class LostUpdateLab {
  static final int TIMES = 1_000_000;
  static int plain;

  public static void main(String[] args) throws Exception {
    Runnable plainIncrements = () -> { for (int i = 0; i < TIMES; i++) plain++; };
    var t1 = Thread.ofPlatform().start(plainIncrements);
    var t2 = Thread.ofPlatform().start(plainIncrements);
    t1.join();
    t2.join();
    System.out.println("plain++ twice a million times: " + plain + "   (" + (2 * TIMES - plain) + " lost)");

    var count = new AtomicInteger();
    var bothHaveRead = new CyclicBarrier(2);
    Runnable readWaitWrite = () -> {
      int seen = count.get();
      try { bothHaveRead.await(); } catch (Exception e) { throw new IllegalStateException(e); }
      count.set(seen + 1);
    };
    var r1 = Thread.ofPlatform().start(readWaitWrite);
    var r2 = Thread.ofPlatform().start(readWaitWrite);
    r1.join();
    r2.join();
    System.out.println("read, wait for the other, write: " + count.get());

    var atomic = new AtomicInteger();
    var bothReady = new CyclicBarrier(2);
    Runnable increment = () -> {
      try { bothReady.await(); } catch (Exception e) { throw new IllegalStateException(e); }
      atomic.incrementAndGet();
    };
    var a1 = Thread.ofPlatform().start(increment);
    var a2 = Thread.ofPlatform().start(increment);
    a1.join();
    a2.join();
    System.out.println("incrementAndGet from two threads: " + atomic.get());
  }
}
