// Deliberately broken (first half): waiting with if (full) await() treats a signal as a reservation,
// so two woken waiters both take the one slot. Waiting in a while loop re-tests the state.
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class ConditionLab {
  static final class Slots {
    final ReentrantLock lock = new ReentrantLock();
    final Condition changed = lock.newCondition();
    final int capacity = 1;
    int used = 1;

    void takeWithIf() throws InterruptedException {
      lock.lock();
      try {
        if (used == capacity) changed.await();
        used++;
      } finally { lock.unlock(); }
    }

    void takeWithWhile() throws InterruptedException {
      lock.lock();
      try {
        while (used == capacity) changed.await();
        used++;
      } finally { lock.unlock(); }
    }

    void release() {
      lock.lock();
      try {
        used--;
        changed.signalAll();
      } finally { lock.unlock(); }
    }

    int waiting() {
      lock.lock();
      try { return lock.getWaitQueueLength(changed); } finally { lock.unlock(); }
    }

    int used() {
      lock.lock();
      try { return used; } finally { lock.unlock(); }
    }
  }

  interface Take { void run(Slots slots) throws InterruptedException; }

  public static void main(String[] args) throws InterruptedException {
    var withIf = new Slots();
    var took = new CountDownLatch(2);
    Thread[] waiters = startWaiters(withIf, Slots::takeWithIf, took);
    awaitWaiting(withIf, 2);
    withIf.release();
    for (Thread waiter : waiters) waiter.join();
    System.out.println("if (full) await():  one slot released to two waiters: used = "
        + withIf.used() + " of " + withIf.capacity);

    var withWhile = new Slots();
    var tookOne = new CountDownLatch(1);
    waiters = startWaiters(withWhile, Slots::takeWithWhile, tookOne);
    awaitWaiting(withWhile, 2);
    withWhile.release();
    if (!tookOne.await(5, TimeUnit.SECONDS)) throw new AssertionError("nobody took the slot");
    awaitWaiting(withWhile, 1);
    System.out.println("while (full) await(): one slot released to two waiters: used = "
        + withWhile.used() + " of " + withWhile.capacity
        + (withWhile.waiting() == 1 ? ", one waiter still waiting" : ""));
    for (Thread waiter : waiters) waiter.interrupt();
    for (Thread waiter : waiters) waiter.join();
  }

  static Thread[] startWaiters(Slots slots, Take take, CountDownLatch took) {
    Thread[] waiters = new Thread[2];
    for (int i = 0; i < waiters.length; i++) {
      waiters[i] = Thread.ofPlatform().start(() -> {
        try {
          take.run(slots);
          took.countDown();
        } catch (InterruptedException e) {
          // the waiter that never got a slot is stopped this way at the end
        }
      });
    }
    return waiters;
  }

  /** Waits until the condition's wait set has the expected size; there is no event to wait on. */
  static void awaitWaiting(Slots slots, int expected) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (slots.waiting() != expected) {
      if (System.nanoTime() > deadline) throw new AssertionError("expected " + expected + " waiters");
      Thread.yield();
    }
  }
}
