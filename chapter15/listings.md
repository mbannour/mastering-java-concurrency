# Chapter 15 — Deadlocks, Livelocks, Starvation and Liveness

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 188)

```text
  try { try {
      second.lock(); first.lock();
      // ... // ...
    } finally { /* cleanup */ } } finally { /* cleanup */ }
```

## Listing 15.1 OrderedLedger.java — compiled on JDK 21; exercised by LivenessTest (PDF page 189)

```text
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
/** Two fixed accounts; all operations acquire locks in increasing index order. */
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
```

## Block 3 (PDF page 190)

```text
          Parent task                      Single worker thread                    Executor queue

                   1       runs on the only worker

                  2                          pool.submit(child)


                                                                                     child queued

       child.get(): waits
3
           for the child

        The child needs the worker; the worker is held by the parent; the parent waits for the
                                               child.
```

## Block 4 (PDF page 191)

```text
jcmd -l
jcmd PID Thread.print -l
jcmd PID Thread.dump_to_file -format=json threads.json
jcmd PID JFR.start name=liveness duration=60s filename=liveness.jfr
```

## Listing 15.2 LivenessTest.java — compiled and run on JDK 21: all groups pass (PDF page 191)

```text
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.ReentrantLock;
final class LivenessTest {
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
  public static void main(String[] args) throws Exception {
    var gate = new AdmissionGate(1);
    check(gate.acquire(budget()));
    check(!gate.acquire(Deadline.after(10, TimeUnit.MILLISECONDS)));
    gate.release(); check(gate.available()==1);
    try { gate.release(); throw new AssertionError(); } catch (IllegalStateException expected) {
    }
    System.out.println("PASS AQS timeout, recovery and over-release detection");
    for (boolean virtual : new boolean[]{false,true}) {
      var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
      var pool = Executors.newFixedThreadPool(8, factory);
      try {
        var g = new AdmissionGate(2); var active = new AtomicInteger();
        var ledger = new OrderedLedger();
        Future<?>[] tasks = new Future<?>[8];
        for (int i=0;i<8;i++) { final int from=i%2;


             tasks[i]=pool.submit(() -> {
               for(int j=0;j<500;j++) {
                 check(g.acquire(budget()));
                 try { check(active.incrementAndGet()<=2); }
                 finally { active.decrementAndGet(); g.release(); }
                 ledger.transfer(from,1-from,1,budget());
                 var s=ledger.snapshot(); check(s.first()>=0 && s.second()>=0 && s.first(
                     )+s.second()==2000);
               } return null;
             });
          }
          for(var t:tasks)t.get(10,TimeUnit.SECONDS);
          check(g.available()==2 && active.get()==0);
          System.out.println("PASS AQS capacity and ordered ledger: "+(virtual?"virtual":
              "platform"));
        } finally { pool.shutdownNow(); check(pool.awaitTermination(5,TimeUnit.SECONDS)); }
      }
      var pool=Executors.newSingleThreadExecutor();
      try {
         var outer=pool.submit(() -> {
           var inner=pool.submit(() -> 42);
           try { inner.get(30,TimeUnit.MILLISECONDS); throw new AssertionError(); }
           catch(TimeoutException expected) { return inner; }
         });
         check(outer.get(3,TimeUnit.SECONDS).get(3,TimeUnit.SECONDS)==42);
        System.out.println("PASS worker starvation reproduced with bounded wait and recovery");
      } finally { pool.shutdownNow(); }
      // Interruptible deadlock: detect actual cycle, then interrupt to clean up.
      var a=new ReentrantLock(); var b=new ReentrantLock(); var held=new CyclicBarrier(2);
      Runnable r1=()->cycle(a,b,held); Runnable r2=()->cycle(b,a,held);
      Thread t1=Thread.ofPlatform().daemon().name("lab-A").start(r1);
      Thread t2=Thread.ofPlatform().daemon().name("lab-B").start(r2);
      try {
         var bean=ManagementFactory.getThreadMXBean(); long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
         boolean found=false;
         while(System.nanoTime()-end<0) {
           long[] ids=bean.findDeadlockedThreads();
           if(ids!=null && Arrays.stream(ids).anyMatch(x->x==t1.threadId()) && Arrays.stream(
               ids).anyMatch(x->x==t2.threadId())) { found=true; break; }
           Thread.sleep(5);
         }
         check(found);
      } finally { t1.interrupt(); t2.interrupt(); t1.join(2000); t2.join(2000); }
      check(!t1.isAlive() && !t2.isAlive());
      System.out.println("PASS platform lock cycle detected and interrupted for cleanup");
   }
   static void cycle(ReentrantLock first, ReentrantLock second, CyclicBarrier held) {
     first.lock();
     try {


         held.await(3,TimeUnit.SECONDS);
         second.lockInterruptibly();
         try { } finally { second.unlock(); }
       } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
       catch(Exception e) { throw new AssertionError(e); }
       finally { first.unlock(); }
   }
```
