import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
// Two fixed accounts; every operation locks 0, then 1. Lines 7–23 are Listing 15.1; the rest was reconstructed for this edition from Chapter 15. Author review required.
final class OrderedLedger {
  private final ReentrantLock[] locks = {new ReentrantLock(), new ReentrantLock()};
  private final long[] balance = {1000, 1000};
  boolean transfer(int from, int to, long amount, Deadline d) throws InterruptedException {
    if (from < 0 || from > 1 || to < 0 || to > 1 || from == to || amount <= 0)
      throw new IllegalArgumentException();
    long n = d.remaining();
    if (n == 0 || !locks[0].tryLock(n, TimeUnit.NANOSECONDS)) return false;
    try {
      n = d.remaining();
      if (n == 0 || !locks[1].tryLock(n, TimeUnit.NANOSECONDS)) return false;
      try {
        if (d.remaining() == 0 || balance[from] < amount) return false;
        balance[from] -= amount;
        balance[to] += amount;
        return true;
      } finally { locks[1].unlock(); }
    } finally { locks[0].unlock(); }
  }
  record Snapshot(long first, long second) {}
  Snapshot snapshot() {
    locks[0].lock();
    try {
      locks[1].lock();
      try { return new Snapshot(balance[0], balance[1]); }
      finally { locks[1].unlock(); }
    } finally { locks[0].unlock(); }
  }
}
