// The fix for DeadlockLab: OrderedLedger takes lock 0, then lock 1, whichever way the money goes.
// Written for this edition from Chapter 15. Author review required.
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class OrderLab {
  static final int ATTEMPTS_EACH_WAY = 100_000;

  public static void main(String[] args) throws Exception {
    var ledger = new OrderedLedger();
    var start = new CyclicBarrier(2);
    var moved = new AtomicLong();
    boolean finished;
    try (var pool = Executors.newFixedThreadPool(2)) {
      var forward = pool.submit(() -> transfers(ledger, 0, 1, start, moved));
      var reverse = pool.submit(() -> transfers(ledger, 1, 0, start, moved));
      finished = forward.get(30, TimeUnit.SECONDS) + reverse.get(30, TimeUnit.SECONDS) == 2 * ATTEMPTS_EACH_WAY;
    }
    var balances = ledger.snapshot();
    System.out.println("both threads finished all " + 2 * ATTEMPTS_EACH_WAY + " attempts: " + finished);
    System.out.println("   " + moved.get() + " moved a unit, the others found the source account empty; balances "
        + balances.first() + " + " + balances.second() + " = " + (balances.first() + balances.second()));
  }

  static int transfers(OrderedLedger ledger, int from, int to, CyclicBarrier start, AtomicLong moved)
      throws Exception {
    start.await(3, TimeUnit.SECONDS);
    int attempts = 0;
    for (int i = 0; i < ATTEMPTS_EACH_WAY; i++) {
      if (ledger.transfer(from, to, 1, Deadline.after(5, TimeUnit.SECONDS))) moved.incrementAndGet();
      attempts++;
    }
    return attempts;
  }
}
