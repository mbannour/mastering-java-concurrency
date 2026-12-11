# Chapter 17 — Testing Concurrent Programs

Every listing, command and transcript that Chapter 17 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only. The book numbers two listings 17.2; both are kept.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 246)

```text
javac -d out source/*.java
javac -cp out -d out chapter17/steps/*.java
java -cp out LuckyTestLab
```

## LuckyTestLab (book page 246)

```text
$ java -cp out LuckyTestLab
sequential test:                     noticed the bug in 0 of 20 runs
stress test, 4 threads x 50 opens:   noticed the bug in 1 of 20 runs
two threads held at a barrier:       noticed the bug in 20 of 20 runs
```

## SleepTestLab (book page 247)

```text
java -cp out SleepTestLab

$ java -cp out SleepTestLab
test that sleeps 50 ms, then checks:    FAILED: the second acquire was not refused
test that waits for the worker's signal: passed
```

## Waiting for the worker's signal (fragment) (book page 248)

Status: fragment; the same pattern is in `chapter17/steps/SleepTestLab.java`.

```java
var entered = new CountDownLatch(1);
...
permits.acquire();
entered.countDown();                              // worker: "I hold the permit"
...
if (!entered.await(5, TimeUnit.SECONDS)) fail();  // test: wait for that, with a limit
```

## Listing 17.1 ConcurrencyTestingLab.java (lines 12–31 of 104) — building the race instead of hoping for it

Book page 249. Status: excerpt; the same lines of `source/ConcurrencyTestingLab.java`.

```java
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
  }
  System.out.println("PASS controlled split update and atomic repair: " + virtual);
```

## Listing 17.2 ConcurrencyTestingLab.java (lines 84–94 of 104) — one failure, three requests, every counter checked

Book page 251. Status: excerpt; the same lines of `source/ConcurrencyTestingLab.java`.

```java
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
```

## ConcurrencyTestingLab (book page 251)

```text
java -cp out ConcurrencyTestingLab

$ java -cp out ConcurrencyTestingLab
PASS controlled split update and atomic repair: false
PASS 100 phased rounds, 400 admissions, capacity and cleanup: false, peak=2
PASS controlled split update and atomic repair: true
PASS 100 phased rounds, 400 admissions, capacity and cleanup: true, peak=2
PASS real TCP injected failure, overload, permit and metrics recovery
```

## Listing 17.2 SplitUpdate.java — requires the JCStress harness; not executed for this edition

Book page 252. Status: complete listing, verbatim in `source/jcstress-lab/SplitUpdate.java`. It needs the JCStress harness, so it is not compiled by `scripts/compile-chapter.sh` or CI; see `source/jcstress-lab/README.md`.

```java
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
