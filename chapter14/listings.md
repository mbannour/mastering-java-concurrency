# Chapter 14 — Atomic Operations, CAS, AQS and the Java Memory Model

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
 for (;;) {
   long old = counter.get();
   if (counter.compareAndSet(old, old + 1)) return old + 1;
 }
```

## Listing 14.1 AdmissionGate.java — compiled on JDK 21; exercised by LivenessTest and 1 more (PDF page 182)

```text
  import java.util.concurrent.locks.AbstractQueuedSynchronizer;
  final class AdmissionGate {
    private final Sync sync;
    AdmissionGate(int capacity) {
      if (capacity <= 0) throw new IllegalArgumentException();
      sync = new Sync(capacity);
    }
    boolean acquire(Deadline d) throws InterruptedException {
      long n = d.remaining();
      if (n == 0 || !sync.tryAcquireSharedNanos(1, n)) return false;
      if (d.remaining() == 0) { release(); return false; }
      return true;
    }
    void release() { sync.releaseShared(1); }
    int available() { return sync.getAvailable(); }
    private static final class Sync extends AbstractQueuedSynchronizer {
      private static final long serialVersionUID = 1L;
      private final int capacity;
      Sync(int n) { capacity = n; setState(n); }
      protected int tryAcquireShared(int n) {
        for (;;) {
          int old = getState(), next = old - n;
          if (next < 0) return -1;
          if (compareAndSetState(old, next)) return next;
        }
      }
      protected boolean tryReleaseShared(int n) {
        for (;;) {
          int old = getState();
          if (n > capacity - old) throw new IllegalStateException("over-release");
          if (compareAndSetState(old, old+n)) return true;


         }
       }
       int getAvailable() { return getState(); }
   }
```
