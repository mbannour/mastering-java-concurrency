# Chapter 9 — Execution Policies and Asynchronous Task Composition

Part II · Concurrent Execution · **LoomServer v0.9**

Two independent calls take 300 ms and 500 ms. Run them so the request waits 500, not 800, without leaking
a permit when one of them times out.

## Sections

- (opening) Two independent calls
- 9.1 Step 1: Can the result itself say what happens next?
- 9.2 Step 2: What does a timeout do to the work?
- 9.3 Step 3: When may the permit be returned?
- 9.4 Step 4: The dashboard
- 9.5 What version 0.9 is, and what it is not
- 9.6 Reproducing this chapter
- 9.7 Part II in review
- 9.8 Exercises · 9.9 Recall · 9.10 References

## What was built

Version 0.9: [`source/AsyncWork.java`](../source/AsyncWork.java), `AsyncWork(name, workers, queue,
capacity)`, a bounded `ThreadPoolExecutor` with `AbortPolicy` and a `Semaphore`. `submit(deadline,
callable)` returns a `CompletableFuture`; the running task, never a queued one, takes the permit, releases it
in `finally` when the operation has really ended, and only then publishes the result. `close()` calls
`shutdownNow()` and completes every never-started task exceptionally. And
[`source/Dashboard.java`](../source/Dashboard.java), an `AutoCloseable` `/dashboard` handler that fans out to
two `AsyncWork` executors (two workers, four queue slots, two permits each), combines the results with
`thenCombine`, and waits within the connection's deadline capped at 750 ms (`request.deadline()`), answering
503 on timeout, interruption or a failed dependency.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter09/steps/*.java
```

| Program | What it shows |
|---|---|
| [`OverlapLab`](steps/OverlapLab.java) | 300 + 500 ms in sequence and overlapped with `Future`; a fast failure noticed only in source order |
| [`ComposeLab`](steps/ComposeLab.java) | `thenApply`, `thenCompose`, `thenCombine`, `allOf`; which thread runs each kind of callback; a failure in the graph |
| [`TimeoutLab`](steps/TimeoutLab.java) | `orTimeout` and `cancel(true)` end the future, not the work |
| [`PermitLab`](steps/PermitLab.java) | a permit tied to the future comes back early; `AsyncWork` returns it when the work ends |

The dashboard itself is served by `java -cp out LoomServer`, whose final `main` (Appendix G) starts a
`DeadlineServer` over the full route table.

## Tests

`java -cp out AsyncTest` ([`source/AsyncTest.java`](../source/AsyncTest.java)) prints:

```text
PASS independent branches overlap and combine
PASS cancellation retains permit, bounded rejection and recovery
PASS shutdown resolves never-started stages and returns running permits
PASS expired stage skips work; exceptional stage releases permit
PASS real TCP dashboard endpoint and connection drain
PASS map, compose, combine, allOf and explicit fallback
```

## Reproducing the chapter

```text
JAVA25_HOME=/path/to/jdk-25 bash scripts/record-chapter09.sh
```

ComposeLab and PermitLab are deterministic except for the thread named on the `thenApplyAsync` line, which
depends on the number of processors and on the Java release: on Java 21 with a common-pool parallelism of one
(two processors) the default executor creates a new thread per task; Java 25 always uses the common pool. The
script accepts either wording for the plain run, and re-runs ComposeLab with `-XX:ActiveProcessorCount=2`,
the recording machine's processor count, on `java` and on `$JAVA25_HOME/bin/java` (skipped when
`JAVA25_HOME` is unset and `java` is not 25), checking the wording each release must print.
OverlapLab, TimeoutLab and the dashboard request measure sleeps and are checked as ranges. The dashboard is
requested once before the recorded request, so the recorded time measures the overlap, not class loading.

## Provenance

- Listings 9.1 and 9.2 are excerpts. [`listings.md`](listings.md) has them as printed.
- `source/AsyncWork.java` (60 lines; the excerpt is lines 28–51), `source/Dashboard.java` (37 lines; the
  excerpt is lines 12–36) and `source/AsyncTest.java` were reconstructed for this edition and await the
  author's review. `Dashboard` has a second constructor taking the two dependency calls, used by `AsyncTest`;
  the no-argument constructor simulates them with sleeps of 100 and 150 ms, as section 9.4 states.
- Every program in `steps/` was written for this edition. The earlier draft's `AsyncTest.java`,
  `Dashboard.java` and `HttpRequest.java` were removed from `src/`; the chapter prints no complete class.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
