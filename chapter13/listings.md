# Chapter 13 — Explicit Locks and Advanced Synchronization

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   try {
       lock.tryLock(1, TimeUnit.SECONDS);               // give up after a second
       mutate(state);
   } finally {
       lock.unlock();
   }
```

## Block 2 (PDF page 169)

```text
        Waiting worker                    lock; used == capacity                     Releasing worker

                   1        tryLock(remaining)


         while (used ==
             capacity)
2
    awaitNanos(remaining):
            lock released

                                                                     lock; used--;
                                                          3
                                                                   signalAll; unlock


      wakes; reacquires;
4   rechecks predicate and
           deadline

                   5          used++; unlock
```

## Listing 13.1 ResourceRegistry.java — compiled on JDK 21; exercised by LockTest (PDF page 169)

```text
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.*;
/** Fixed slot budget; no application work under the lock. */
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
```

## Listing 13.2 AdvancedLocks.java — compiled on JDK 21; exercised by LockTest (PDF page 171)

```text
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



              Reader                          StampedLock; x, y                             Writer

                         tryOptimisticRead() →
                    1
                                   stamp

                   2               copy x

                                                                  writeLock; x = n; y =
                                                           3
                                                                       -n; unlock

                             copy y: from a later
                   4
                                    write

                             validate(stamp) →
                   5
                                   false


           discard copies;
  6     readLock; copy both;
            unlockRead
```

## Block 5 (PDF page 172)

```text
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
```

## Listing 13.3 LockRoutes.java — compiled on JDK 21; exercised indirectly by ServerTest and 12 more test classes (PDF page 173)

```text
import java.util.concurrent.TimeUnit;
final class LockRoutes {
  private final ResourceRegistry slots = new ResourceRegistry(2);
  HttpResponse work(HttpRequest request) {
    long start = System.nanoTime();
    Deadline parent = request.deadline();
    Deadline d = parent == null ? Deadline.after(200, TimeUnit.MILLISECONDS)
        : new Deadline(parent.start(), Math.min(parent.budget(),
        start - parent.start() + 200_000_000L));
    try {
      if (!slots.acquire(d)) return busy();
      try {
        Thread.sleep(100);
        if (parent != null && parent.remaining() == 0) return busy();
        return HttpResponse.text(200, "OK", "Slot processed");
      } finally { slots.release(); }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return busy();
    }
  }
  HttpResponse stats() {
    return HttpResponse.text(200, "OK", slots.snapshot().toString());
  }
  private static HttpResponse busy() {
    return HttpResponse.text(503, "Service Unavailable", "Slot unavailable");
  }
}
```

## Listing 13.4 LockTest.java — compiled and run on JDK 21: all groups pass (PDF page 174)

```text
  import java.util.*;
  import java.util.concurrent.*;
  import java.util.concurrent.locks.*;
  final class LockTest {
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
    static ExecutorService executor(boolean virtual) {
      return virtual ? Executors.newVirtualThreadPerTaskExecutor()
          : Executors.newFixedThreadPool(8);
    }
    static void registry(boolean virtual) throws Exception {
      var r = new ResourceRegistry(1);
      check(r.acquire(budget()));
      try (var ex = executor(virtual)) {
        try {
          var timeout = ex.submit(() -> r.acquire(Deadline.after(30, TimeUnit.MILLISECONDS)));
          check(!timeout.get(3, TimeUnit.SECONDS));
          var entered = new CountDownLatch(1);


  var waiter = ex.submit(() -> { entered.countDown();
    if (!r.acquire(budget())) return false;
    try { return r.snapshot().used() == 1; }
    finally { r.release(); }
  });
  check(entered.await(2, TimeUnit.SECONDS));
  r.release();
  check(waiter.get(3, TimeUnit.SECONDS));
  check(r.snapshot().used() == 0);
  var jobs = new ArrayList<Future<?>>();
  for (int i=0;i<100;i++) jobs.add(ex.submit(() -> {
    check(r.acquire(budget()));
    try { check(r.snapshot().used()==1); }
    finally { r.release(); }
    return null;
  }));
  for (var f:jobs) f.get(5,TimeUnit.SECONDS);
  check(r.snapshot().used()==0);
} finally { if (r.snapshot().used()!=0) throw new AssertionError("leak"); }
```

## Block 8 (PDF page 175)

```text
   ↪  "+(virtual?"virtual":"platform"));
```

## Block 9 (PDF page 175)

```text
started.countDown();
try { lock.lockInterruptibly(); try { observed.complete(false); } finally { lock.unlock();
  } }
catch (InterruptedException e) { observed.complete(true); }
```

## Block 10 (PDF page 175)

```text
t.start(); check(started.await(2,TimeUnit.SECONDS));
t.interrupt(); check(observed.get(3,TimeUnit.SECONDS));
```

## Block 11 (PDF page 175)

```text
var jobs = new ArrayList<Future<?>>();
for(int j=0;j<4;j++) jobs.add(ex.submit(() -> {
  for(int i=1;i<=2000;i++) { check(c.replaceAndInspect(i)==i); p.write(i); }
}));


          for(int j=0;j<4;j++) jobs.add(ex.submit(() -> {
            for(int i=0;i<5000;i++) { var v=p.read();check(v.x()==-v.y());check(c.read()>=0); }
          }));
          for(var f:jobs) f.get(10,TimeUnit.SECONDS);
        }
        System.out.println("PASS downgrade and optimistic snapshots: "+(virtual?"virtual":"platform"));
      }
      static void tcp() throws Exception {
        try(var d=new Dashboard();var server=new
            DeadlineServer(0,ResourceRoutes.create(d),2,4,2000,10000)) {
          var loop=CancellationTest.start(server);
          try {
            check(CacheTest.request(server,"/slot-work").contains("Slot processed"));
            check(CacheTest.request(server,"/slot-stats").contains("used=0"));
          } finally {server.beginDrain();}
          loop.get(5,TimeUnit.SECONDS);check(server.awaitTermination(5,TimeUnit.SECONDS));
        }
        System.out.println("PASS real TCP slot work and recovery");
      }
      public static void main(String[] args) throws Exception {
        for(boolean v:new boolean[]{false,true}) {registry(v);interrupted(v);readers(v);} tcp();
      }
  }
```

## Block 12 (PDF page 176)

```text
  mkdir -p build
  javac --release 21 -Xlint:all -d build src/*.java
  java -cp build LoomServer 8080 4 16
```

## Block 13 (PDF page 176)

```text
  curl -i http://localhost:8080/slot-work
  curl -i http://localhost:8080/slot-stats
  java -cp build LockTest
```
