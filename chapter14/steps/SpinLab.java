// Deliberately insufficient: SpinLock (Listing 14.1) is a correct lock built from compare-and-set
// alone, and it has no way to wait, so its waiter burns a processor for the whole wait.
// AdmissionGate's waiter, queued and parked by AbstractQueuedSynchronizer, uses next to none.
// The attempt count and the processor time vary with the machine; the contrast does not.
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class SpinLab {
  static final long HOLD_MILLIS = 500;
  static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
  static final class SpinLock {
    private final AtomicBoolean held = new AtomicBoolean();
    final AtomicLong attempts = new AtomicLong();
    void lock() {
      while (!held.compareAndSet(false, true)) attempts.incrementAndGet();
    }
    void unlock() { held.set(false); }
  }

  interface Acquire { void run() throws InterruptedException; }

  record Observation(Thread.State state, long cpuMillis) {}

  public static void main(String[] args) throws InterruptedException {
    if (!THREADS.isCurrentThreadCpuTimeSupported())
      throw new IllegalStateException("this JVM cannot measure thread CPU time");

    var spin = new SpinLock();
    spin.lock();
    Observation spinning = measure(spin::lock, spin::unlock);
    System.out.printf("SpinLock:      while waiting %d ms the waiter was %s, made %d million attempts"
        + " and used %d ms of CPU%n", HOLD_MILLIS, spinning.state(), spin.attempts.get() / 1_000_000,
        spinning.cpuMillis());

    var gate = new AdmissionGate(1);
    if (!gate.acquire(Deadline.after(1, TimeUnit.SECONDS)))
      throw new IllegalStateException("gate busy");
    Observation parked = measure(() -> {
      if (!gate.acquire(Deadline.after(5, TimeUnit.SECONDS)))
        throw new IllegalStateException("timed out");
    }, gate::release);
    System.out.printf("AdmissionGate: while waiting %d ms the waiter was %s and used %d ms of CPU%n",
        HOLD_MILLIS, parked.state(), parked.cpuMillis());
  }

  /** The caller holds the lock; a waiter tries to take it while the caller keeps it HOLD_MILLIS. */
  static Observation measure(Acquire acquire, Runnable release) throws InterruptedException {
    var cpuNanos = new AtomicLong(-1);
    Thread waiter = Thread.ofPlatform().start(() -> {
      long before = THREADS.getCurrentThreadCpuTime();
      try {
        acquire.run();
      } catch (InterruptedException e) {
        return;
      }
      cpuNanos.set(THREADS.getCurrentThreadCpuTime() - before);
      release.run();
    });
    Thread.sleep(HOLD_MILLIS / 2);
    Thread.State state = waiter.getState();

    Thread.sleep(HOLD_MILLIS / 2);
    release.run();
    waiter.join();
    return new Observation(state, TimeUnit.NANOSECONDS.toMillis(cpuNanos.get()));
  }
}
