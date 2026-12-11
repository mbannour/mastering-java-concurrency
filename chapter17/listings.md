# Chapter 17 — Testing Concurrent Programs

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 210)

```text
var entered = new CountDownLatch(1);
var release = new CountDownLatch(1);
// Worker: entered.countDown(); release.await();
// Coordinator:
try {
  if (!entered.await(3, TimeUnit.SECONDS))
      throw new AssertionError("checkpoint not reached");
  // inspect state; trigger competing operation
} finally {
  release.countDown();
}
```

## Listing 17.1 ConcurrencyTestingLab.java — compiled and run on JDK 21: all groups pass (PDF page 212)

```text
  import java.util.concurrent.*;
  import java.util.concurrent.atomic.*;
  import java.util.*;
  /** Test-only experiments; no fault-injection endpoint in the CLI server. */
  final class ConcurrencyTestingLab {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
    static ExecutorService executor(boolean virtual) {
      return virtual ? Executors.newVirtualThreadPerTaskExecutor()
          : Executors.newFixedThreadPool(4);
    }
    static void race(boolean virtual) throws Exception {
      var counter = new AtomicInteger(100);
      var barrier = new CyclicBarrier(2);
      try (var ex = executor(virtual)) {


Callable<Void> split = () -> {
   int old = counter.get();
   barrier.await(3, TimeUnit.SECONDS);
   counter.set(old + 1);
   return null;
};
var a = ex.submit(split); var b = ex.submit(split);
a.get(5, TimeUnit.SECONDS); b.get(5, TimeUnit.SECONDS);
check(counter.get() == 101);
counter.set(100);
a = ex.submit(() -> { counter.incrementAndGet(); return null; });
b = ex.submit(() -> { counter.incrementAndGet(); return null; });
a.get(5, TimeUnit.SECONDS); b.get(5, TimeUnit.SECONDS);
check(counter.get() == 102);
```

## Block 3 (PDF page 213)

```text
var futures = new ArrayList<Future<?>>();
for (int w=0; w<4; w++) futures.add(ex.submit(() -> {
  try {
     for (int round=0; round<100; round++) {
       int p = phase.arrive();
       phase.awaitAdvanceInterruptibly(p, 5, TimeUnit.SECONDS);
       check(gate.acquire(budget()));
       try {
         int n = active.incrementAndGet();
         try { peak.accumulateAndGet(n, Math::max); check(n<=2); }
         finally { active.decrementAndGet(); }
         completed.incrementAndGet();
       } finally { gate.release(); }
     }
  } finally { phase.arriveAndDeregister(); }
  return null;
}));
for (var f : futures) f.get(20, TimeUnit.SECONDS);
```

## Block 4 (PDF page 213)

```text
  virtual + ", peak=" + peak.get());
```

## Block 5 (PDF page 214)

```text
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var route = bulk.protect(r -> {
          if (calls.incrementAndGet()==1) {
            entered.countDown();
            try { check(release.await(5, TimeUnit.SECONDS)); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new
                  IllegalStateException(e); }
            throw new IllegalStateException("injected failure");
          }
          return HttpResponse.text(200,"OK","recovered");
        });
        var router = new Router.Builder().metrics(metrics).add("GET","/fault",route).build();
        try (var server = new DeadlineServer(0,router,2,4,2000,10000);
        var ex = Executors.newSingleThreadExecutor()) {
          var loop = CancellationTest.start(server);
          try {
            var first = ex.submit(() -> CacheTest.request(server,"/fault"));
            check(entered.await(3,TimeUnit.SECONDS));
            check(bulk.available()==0);
            check(CacheTest.request(server,"/fault").contains("503"));
            release.countDown();
            check(first.get(5,TimeUnit.SECONDS).contains("500"));
            check(CacheTest.request(server,"/fault").contains("recovered"));
            var s=metrics.snapshot();
            check(s.started()==3 && s.completed()==3 && s.active()==0 && s.failed()==2);
            check(bulk.available()==1 && bulk.rejected()==1);
          } finally { release.countDown(); server.beginDrain(); }
          loop.get(5,TimeUnit.SECONDS);
          check(server.awaitTermination(5,TimeUnit.SECONDS));
        }
        System.out.println("PASS real TCP injected failure, overload, permit and metrics recovery");
      }
      public static void main(String[] args) throws Exception {
        for (boolean v : new boolean[]{false,true}) { race(v); phases(v); }
        fault();
      }
  }
```

## Listing 17.2 SplitUpdate.java — requires the JCStress harness; not executed for this edition (PDF page 215)

```text
package loomlab;
import java.util.concurrent.atomic.AtomicInteger;
import org.openjdk.jcstress.annotations.*;
import org.openjdk.jcstress.infra.results.I_Result;
@JCStressTest
@Outcome(id="2", expect=Expect.ACCEPTABLE,
desc="Both updates preserved")
@Outcome(id="1", expect=Expect.FORBIDDEN,
desc="Lost update violates counter contract")
@Outcome(expect=Expect.FORBIDDEN, desc="Unexpected result")
@State
public class SplitUpdate {
  private final AtomicInteger counter = new AtomicInteger();
  @Actor public void first() { counter.set(counter.get()+1); }
  @Actor public void second() { counter.set(counter.get()+1); }
  @Arbiter public void observe(I_Result r) { r.r1 = counter.get(); }
}
```

## Block 7 (PDF page 215)

```text
PASS controlled split update and atomic repair: false
PASS 100 phased rounds, 400 admissions, capacity and cleanup: false, peak=2
PASS controlled split update and atomic repair: true
PASS 100 phased rounds, 400 admissions, capacity and cleanup: true, peak=2
PASS real TCP injected failure, overload, permit and metrics recovery
```

## Block 8 (PDF page 216)

```text
  bash run-tests.sh
  mkdir -p build
  javac --release 21 -Xlint:all -d build src/*.java
  java -cp build ConcurrencyTestingLab
```
