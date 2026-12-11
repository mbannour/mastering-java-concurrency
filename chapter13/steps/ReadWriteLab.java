// The rules of ReentrantReadWriteLock and StampedLock, asked directly: readers share, a writer
// excludes everyone, a reader cannot upgrade, a writer can downgrade, and an optimistic stamp
// is only a question that must be validated.
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.StampedLock;

public class ReadWriteLab {
  public static void main(String[] args) throws InterruptedException {
    var lock = new ReentrantReadWriteLock();

    lock.readLock().lock();
    System.out.println("I hold the read lock.   Another thread can read:  " + anotherThreadCan(lock.readLock()));
    System.out.println("                        Another thread can write: " + anotherThreadCan(lock.writeLock()));
    boolean upgraded = lock.writeLock().tryLock();
    System.out.println("                        I can upgrade to write:   " + upgraded);
    if (upgraded) lock.writeLock().unlock();
    lock.readLock().unlock();

    lock.writeLock().lock();
    System.out.println("I hold the write lock.  Another thread can read:  " + anotherThreadCan(lock.readLock()));
    boolean downgraded = lock.readLock().tryLock();
    System.out.println("                        I can downgrade to read:  " + downgraded);
    lock.writeLock().unlock();
    System.out.println("After downgrading.      Another thread can read:  " + anotherThreadCan(lock.readLock()));
    System.out.println("                        Another thread can write: " + anotherThreadCan(lock.writeLock()));
    if (downgraded) lock.readLock().unlock();

    var stamped = new StampedLock();
    long stamp = stamped.tryOptimisticRead();
    System.out.println("Optimistic read, nobody wrote:       still valid: " + stamped.validate(stamp));
    stamp = stamped.tryOptimisticRead();
    Thread writer = Thread.ofPlatform().start(() -> stamped.unlockWrite(stamped.writeLock()));
    writer.join();
    System.out.println("Optimistic read, a write in between: still valid: " + stamped.validate(stamp));
  }

  static boolean anotherThreadCan(Lock lock) throws InterruptedException {
    var acquired = new AtomicBoolean();
    Thread other = Thread.ofPlatform().start(() -> {
      if (lock.tryLock()) {
        acquired.set(true);
        lock.unlock();
      }
    });
    other.join();
    return acquired.get();
  }
}
