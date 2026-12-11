// Deliberately insufficient (first trial): a thread waiting to enter a synchronized block cannot be
// interrupted and cannot time out. The three ReentrantLock trials each do something a monitor cannot.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class WaitingLab {
  static final long HOLD_MILLIS = 1000;
  static final long INTERRUPT_AFTER_MILLIS = 200;

  interface Attempt { String run() throws InterruptedException; }

  public static void main(String[] args) throws InterruptedException {
    Object monitor = new Object();
    trial("synchronized, interrupted at 0.2 s:", true, monitorHolder(monitor), () -> {
      synchronized (monitor) { return "got the monitor"; }
    });

    var lock = new ReentrantLock();
    trial("lock.tryLock():", false, lockHolder(lock),
        () -> lock.tryLock() ? acquired(lock) : "gave up, lock busy");
    trial("lock.tryLock(300 ms):", false, lockHolder(lock),
        () -> lock.tryLock(300, TimeUnit.MILLISECONDS) ? acquired(lock) : "gave up, timed out");
    trial("lock.lockInterruptibly(), interrupted at 0.2 s:", true, lockHolder(lock), () -> {
      try {
        lock.lockInterruptibly();
      } catch (InterruptedException e) {
        return "gave up, interrupted";
      }
      return acquired(lock);
    });
  }

  static String acquired(ReentrantLock lock) {
    lock.unlock();
    return "got the lock";
  }

  interface Holder { void hold(CountDownLatch holding); }

  static Holder monitorHolder(Object monitor) {
    return holding -> { synchronized (monitor) { holdFor(holding); } };
  }

  static Holder lockHolder(ReentrantLock lock) {
    return holding -> {
      lock.lock();
      try { holdFor(holding); } finally { lock.unlock(); }
    };
  }

  static void holdFor(CountDownLatch holding) {
    holding.countDown();
    try {
      Thread.sleep(HOLD_MILLIS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  static void trial(String label, boolean interrupt, Holder holder, Attempt attempt) throws InterruptedException {
    var held = new CountDownLatch(1);
    Thread holding = Thread.ofPlatform().start(() -> holder.hold(held));
    held.await();
    String[] outcome = new String[1];
    long[] elapsed = new long[1];
    Thread waiter = Thread.ofPlatform().start(() -> {
      long start = System.nanoTime();
      try {
        outcome[0] = attempt.run();
      } catch (InterruptedException e) {
        outcome[0] = "interrupted";
      }
      elapsed[0] = System.nanoTime() - start;
    });
    if (interrupt) {
      Thread.sleep(INTERRUPT_AFTER_MILLIS);
      waiter.interrupt();
    }
    waiter.join();
    holding.join();
    System.out.printf("%-48s %s after %.1f s%n", label, outcome[0], elapsed[0] / 1e9);
  }
}
