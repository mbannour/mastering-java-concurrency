// Deliberately insufficient (first line): polite retries with tryLock prevent deadlock, but two threads
// that take their locks in opposite order and retry in step never finish. The second line is the same
// code with one lock order. Written for this edition from Chapter 15. Author review required.
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class LivelockLab {
  static final int ROUNDS = 1000;

  public static void main(String[] args) throws Exception {
    System.out.println("opposite order, retry in step: " + run(true));
    System.out.println("same order, retry in step:     " + run(false));
  }

  static String run(boolean opposite) throws Exception {
    var locks = new ReentrantLock[]{new ReentrantLock(), new ReentrantLock()};
    var step = new CyclicBarrier(2);
    var attempts = new AtomicInteger();
    var completed = new AtomicInteger();
    var queuedWaiters = new AtomicInteger();
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(() -> polite(locks[0], locks[1], step, attempts, completed, queuedWaiters));
      var b = pool.submit(() -> opposite
          ? polite(locks[1], locks[0], step, attempts, completed, queuedWaiters)
          : polite(locks[0], locks[1], step, attempts, completed, queuedWaiters));
      a.get(30, TimeUnit.SECONDS);
      b.get(30, TimeUnit.SECONDS);
    }
    return attempts.get() + " attempts, " + completed.get() + " completed, "
        + (queuedWaiters.get() == 0 ? "nobody ever blocked" : queuedWaiters.get() + " blocked waits");
  }

  /** One attempt per round: take the first lock, meet the other thread, try the second, let go, meet again. */
  static Void polite(ReentrantLock first, ReentrantLock second, CyclicBarrier step,
      AtomicInteger attempts, AtomicInteger completed, AtomicInteger queuedWaiters) throws Exception {
    for (int round = 0; round < ROUNDS; round++) {
      step.await(3, TimeUnit.SECONDS);
      attempts.incrementAndGet();
      boolean haveFirst = first.tryLock();
      step.await(3, TimeUnit.SECONDS);
      if (haveFirst && second.tryLock()) {
        completed.incrementAndGet();
        second.unlock();
      }
      if (first.hasQueuedThreads() || second.hasQueuedThreads()) queuedWaiters.incrementAndGet();
      step.await(3, TimeUnit.SECONDS);
      if (haveFirst) first.unlock();
    }
    return null;
  }
}
