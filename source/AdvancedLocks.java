import java.util.concurrent.locks.*;
final class AdvancedLocks {
  record Pair(long x, long y) {}
  static final class Catalog {
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private long version;
    long read() {
      lock.readLock().lock();
      try { return version; }
      finally { lock.readLock().unlock(); }
    }
    long replaceAndInspect(long next) {
      lock.writeLock().lock();
      try {
        version = next;
        lock.readLock().lock();
      } finally { lock.writeLock().unlock(); }
      try { return version; }
      finally { lock.readLock().unlock(); }
    }
  }
  static final class Coordinates {
    private final StampedLock lock = new StampedLock();
    private long x, y;
    void write(long n) {
      long s = lock.writeLock();
      try { x = n; y = -n; }
      finally { lock.unlockWrite(s); }
    }
    Pair read() {
      long s = lock.tryOptimisticRead();
      long a = x, b = y;
      if (!lock.validate(s)) {
        s = lock.readLock();
        try { a = x; b = y; }
        finally { lock.unlockRead(s); }
      }
      return new Pair(a, b);
    }
  }
}
