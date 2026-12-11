import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.*;
// Lines 14–36 are Listing 13.1; the rest was reconstructed for this edition. Author review required.
final class ResourceRegistry {
  record Snapshot(int capacity, int used) {}
  private final ReentrantLock lock = new ReentrantLock(true);
  private final Condition available = lock.newCondition();
  private final int capacity;
  private int used;
  ResourceRegistry(int capacity) {
    if (capacity <= 0) throw new IllegalArgumentException();
    this.capacity = capacity;
  }
  boolean acquire(Deadline deadline) throws InterruptedException {
    long n = deadline.remaining();
    if (n == 0 || !lock.tryLock(n, TimeUnit.NANOSECONDS)) return false;
    try {
      while (used == capacity) {
        n = deadline.remaining();
        if (n == 0) return false;
        available.awaitNanos(n);
      }
      if (deadline.remaining() == 0) return false;
      used++;
      return true;
    } finally { lock.unlock(); }
  }
  void release() {
    lock.lock();
    try {
      if (used == 0) throw new IllegalStateException("no slots held");
      used--;
      available.signalAll();
    } finally { lock.unlock(); }
  }
  Snapshot snapshot() {
    lock.lock();
    try { return new Snapshot(capacity, used); }
    finally { lock.unlock(); }
  }
}
