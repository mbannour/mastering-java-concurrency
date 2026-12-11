// What a successful compare-and-set proves: that the value is the same now, not that nothing
// happened in between (the ABA problem), and that of several threads racing from one value
// exactly one wins.
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicStampedReference;

public class AbaLab {
  static final String A = "A", B = "B", C = "C";

  public static void main(String[] args) throws Exception {
    var plain = new AtomicReference<>(A);
    String seen = plain.get();
    plain.set(B);
    plain.set(A);
    System.out.println("AtomicReference:        compareAndSet(A, C) after A -> B -> A: "
        + plain.compareAndSet(seen, C));

    var stamped = new AtomicStampedReference<>(A, 0);
    int[] stampHolder = new int[1];
    String seenWithStamp = stamped.get(stampHolder);
    int seenStamp = stampHolder[0];
    stamped.set(B, seenStamp + 1);
    stamped.set(A, seenStamp + 2);
    System.out.println("AtomicStampedReference: compareAndSet(A, C, stamp " + seenStamp + ") when the stamp is "
        + stamped.getStamp() + ": " + stamped.compareAndSet(seenWithStamp, C, seenStamp, seenStamp + 3));

    var value = new AtomicInteger(10);
    var bothRead = new CyclicBarrier(2);
    var firstDone = new CyclicBarrier(2);
    boolean[] won = new boolean[2];
    Thread first = Thread.ofPlatform().start(() -> {
      int read = value.get();
      await(bothRead);
      won[0] = value.compareAndSet(read, 11);
      await(firstDone);
    });
    Thread second = Thread.ofPlatform().start(() -> {
      int read = value.get();
      await(bothRead);
      await(firstDone);
      won[1] = value.compareAndSet(read, 12);
    });
    first.join();
    second.join();
    System.out.println("two threads read 10: CAS(10, 11) -> " + won[0] + ", CAS(10, 12) -> " + won[1]
        + ", value " + value.get());
  }

  static void await(CyclicBarrier barrier) {
    try {
      barrier.await();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
