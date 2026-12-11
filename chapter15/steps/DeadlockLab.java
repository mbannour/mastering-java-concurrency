// Deliberately broken: each transfer locks its source account, then its destination, so two opposite
// transfers wait for each other forever. Written for this edition from Chapter 15. Author review required.
// The second lock is taken with lockInterruptibly, which is the only reason the lab can end its deadlocks.
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class DeadlockLab {
  static final class SourceFirstLedger {
    final ReentrantLock[] locks = {new ReentrantLock(), new ReentrantLock()};
    final long[] balance = {1000, 1000};
    final CyclicBarrier bothHoldTheirSource = new CyclicBarrier(2);

    void transfer(int from, int to, long amount) throws Exception {
      locks[from].lock();
      try {
        bothHoldTheirSource.await(3, TimeUnit.SECONDS);
        locks[to].lockInterruptibly();
        try {
          balance[from] -= amount;
          balance[to] += amount;
        } finally { locks[to].unlock(); }
      } finally { locks[from].unlock(); }
    }
  }

  public static void main(String[] args) throws Exception {
    run("platform threads", Thread.ofPlatform().factory());
    run("virtual threads", Thread.ofVirtual().factory());
  }

  static void run(String kind, ThreadFactory factory) throws Exception {
    var ledger = new SourceFirstLedger();
    Thread a = transferThread(factory, "transfer-A", ledger, 0, 1);
    Thread b = transferThread(factory, "transfer-B", ledger, 1, 0);
    a.start();
    b.start();
    Thread.sleep(1000);
    System.out.println(kind + ", one second later: A alive " + a.isAlive() + ", B alive " + b.isAlive()
        + ", balances " + ledger.balance[0] + " / " + ledger.balance[1]);
    for (String line : detectorReport()) System.out.println("   the JVM's deadlock detector reports: " + line);
    a.interrupt();
    b.interrupt();
    a.join(3000);
    b.join(3000);
    if (a.isAlive() || b.isAlive()) throw new IllegalStateException("interruption did not end the deadlock");
  }

  static Thread transferThread(ThreadFactory factory, String name, SourceFirstLedger ledger, int from, int to) {
    Thread thread = factory.newThread(() -> {
      try { ledger.transfer(from, to, 1); }
      catch (InterruptedException e) { /* the lab ends the deadlock this way */ }
      catch (Exception e) { throw new IllegalStateException(e); }
    });
    thread.setName(name);
    return thread;
  }

  static List<String> detectorReport() {
    var bean = ManagementFactory.getThreadMXBean();
    long[] ids = bean.findDeadlockedThreads();
    if (ids == null) return List.of("nothing");
    var lines = new ArrayList<String>();
    for (ThreadInfo info : bean.getThreadInfo(ids)) {
      if (info != null) lines.add(info.getThreadName() + " waits for a lock owned by " + info.getLockOwnerName());
    }
    lines.sort(null);
    return lines.isEmpty() ? List.of("nothing") : lines;
  }
}
