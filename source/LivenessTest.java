// Reconstructed for this edition from Chapters 14 and 15; not printed in full in the book. Author review required.
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

public class LivenessTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }

  /** Some states (a parked thread, a detected cycle) have no event to wait for, so they are polled. */
  static void waitFor(BooleanSupplier condition, String what) {
    long start = System.nanoTime();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5)) throw new AssertionError(what);
      Thread.yield();
    }
  }

  static void gateTimeoutAndOverRelease() throws Exception {
    var gate = new AdmissionGate(1);
    check(gate.acquire(budget()), "first acquire");
    long start = System.nanoTime();
    check(!gate.acquire(Deadline.after(50, TimeUnit.MILLISECONDS)), "full gate refuses at the deadline");
    check(System.nanoTime() - start >= TimeUnit.MILLISECONDS.toNanos(50), "the refusal waited for its budget");
    gate.release();
    check(gate.available() == 1 && gate.acquire(budget()), "a release lets the next caller in");
    gate.release();
    try {
      gate.release();
      throw new AssertionError("over-release accepted");
    } catch (IllegalStateException expected) { }
    check(gate.available() == 1, "over-release left the state unchanged");
    System.out.println("PASS AQS timeout, recovery and over-release detection");
  }

  static void capacityAndLedger(boolean virtual) throws Exception {
    var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
    var gate = new AdmissionGate(2);
    var active = new AtomicInteger();
    var peak = new AtomicInteger();
    var ledger = new OrderedLedger();
    var moved = new AtomicLong();
    var start = new CountDownLatch(1);
    try (var pool = Executors.newThreadPerTaskExecutor(factory)) {
      var tasks = new Future<?>[8];
      for (int i = 0; i < tasks.length; i++) {
        int from = i % 2;
        tasks[i] = pool.submit(() -> {
          start.await();
          for (int j = 0; j < 500; j++) {
            check(gate.acquire(budget()), "gate admission within budget");
            try {
              int inside = active.incrementAndGet();
              peak.accumulateAndGet(inside, Math::max);
              check(inside <= 2, "more than two inside the gate");
            } finally { active.decrementAndGet(); gate.release(); }
            if (ledger.transfer(from, 1 - from, 1, budget())) moved.incrementAndGet();
            var s = ledger.snapshot();
            check(s.first() >= 0 && s.second() >= 0 && s.first() + s.second() == 2000, "ledger invariant");
          }
          return null;
        });
      }
      start.countDown();
      for (var task : tasks) task.get(20, TimeUnit.SECONDS);
    }
    var s = ledger.snapshot();
    check(gate.available() == 2 && active.get() == 0 && peak.get() <= 2, "gate returned to rest");
    check(s.first() + s.second() == 2000 && moved.get() > 0, "total conserved, transfers completed");
    System.out.println("PASS AQS capacity and ordered ledger: " + (virtual ? "virtual" : "platform"));
  }

  static void workerStarvation() throws Exception {
    var innerStarted = new AtomicBoolean();
    try (var pool = Executors.newSingleThreadExecutor()) {
      var outer = pool.submit(() -> {
        var inner = pool.submit(() -> { innerStarted.set(true); return 42; });
        try {
          inner.get(100, TimeUnit.MILLISECONDS);
          throw new AssertionError("inner ran although the only worker was busy");
        } catch (TimeoutException expected) {
          check(!innerStarted.get(), "inner started while outer held the worker");
          return inner;
        }
      });
      var inner = outer.get(3, TimeUnit.SECONDS);
      check(inner.get(3, TimeUnit.SECONDS) == 42, "inner runs once the worker is released");
    }
    try (var outerPool = Executors.newSingleThreadExecutor();
         var innerPool = Executors.newSingleThreadExecutor()) {
      var outer = outerPool.submit(() -> innerPool.submit(() -> 42).get(3, TimeUnit.SECONDS));
      check(outer.get(5, TimeUnit.SECONDS) == 42, "dependent work on a separate executor completes");
    }
    System.out.println("PASS worker starvation reproduced with bounded wait and recovery");
  }

  static void lockCycle() throws Exception {
    var a = new ReentrantLock();
    var b = new ReentrantLock();
    var held = new CyclicBarrier(2);
    var interrupted = new AtomicInteger();
    Thread t1 = Thread.ofPlatform().name("cycle-A").start(() -> cycle(a, b, held, interrupted));
    Thread t2 = Thread.ofPlatform().name("cycle-B").start(() -> cycle(b, a, held, interrupted));
    try {
      var bean = ManagementFactory.getThreadMXBean();
      waitFor(() -> {
        long[] ids = bean.findDeadlockedThreads();
        return ids != null && Arrays.stream(ids).anyMatch(id -> id == t1.threadId())
            && Arrays.stream(ids).anyMatch(id -> id == t2.threadId());
      }, "the detector never reported the platform cycle");
    } finally {
      t1.interrupt(); t2.interrupt();
      t1.join(3000); t2.join(3000);
    }
    // Once one side backs off, the other may take the freed lock before it notices its own interrupt.
    check(!t1.isAlive() && !t2.isAlive() && interrupted.get() >= 1, "interruption ended the cycle");
    check(!a.isLocked() && !b.isLocked(), "both locks released on the way out");
    check(ManagementFactory.getThreadMXBean().findDeadlockedThreads() == null, "no cycle remains");
    System.out.println("PASS platform lock cycle detected and interrupted for cleanup");
  }

  static void cycle(ReentrantLock first, ReentrantLock second, CyclicBarrier held, AtomicInteger interrupted) {
    first.lock();
    try {
      held.await(3, TimeUnit.SECONDS);
      second.lockInterruptibly();
      second.unlock();
    } catch (InterruptedException e) {
      interrupted.incrementAndGet();
    } catch (BrokenBarrierException | TimeoutException e) {
      throw new AssertionError(e);
    } finally { first.unlock(); }
  }

  public static void main(String[] args) throws Exception {
    gateTimeoutAndOverRelease();
    capacityAndLedger(false);
    capacityAndLedger(true);
    workerStarvation();
    lockCycle();
  }
}
