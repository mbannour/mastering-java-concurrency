# Chapter 6 — Task Execution and Worker Pools

Part II · Concurrent Execution · **LoomServer v0.6**

Threads are not free. Who creates them, how many may exist, and what happens to the connection that
arrives when they are all busy?

## Sections

- 6.1 Step 1: What is a task, if it is not a thread?
- 6.2 Step 2: What if the line has no end?
- 6.3 Step 3: What happens to the one who does not fit?
- 6.4 Break it: the tasks that never ran
- 6.5 What reuse changes
- 6.6 What version 0.6 is, and what it is not
- 6.7 Reproducing this chapter
- 6.8 Exercises · 6.9 Recall · 6.10 References

## What was built

Version 0.6, [`source/PoolServer.java`](../source/PoolServer.java): a fixed `ThreadPoolExecutor` (workers named
`loom-pool-N`, no inherited thread-locals) with a bounded `ArrayBlockingQueue` and `AbortPolicy`. Every
accepted socket, queued or running, is registered in `owned`; a rejected one is counted and closed by the
acceptor; `close()` closes every registered socket, calls `shutdownNow()` and deregisters the tasks that
never ran. `awaitTermination` reports whether the workers finished.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter06/steps/*.java
```

| Program | What it shows |
|---|---|
| [`PoolLab`](steps/PoolLab.java) | core 2, maximum 4, queue 3, eight tasks that never finish: start, queue, grow, reject; then a `Callable` result and a failure through `Future` |
| [`Step2FixedPool`](steps/Step2FixedPool.java) `[PORT]` | `Executors.newFixedThreadPool(4)` in the accept loop (Listing 6.1): an unbounded line of open sockets |
| [`RunPool`](steps/RunPool.java) `[WORKERS] [QUEUE] [PORT]` | launches `PoolServer` with a `/stats` route (`owned=… queued=… rejected=…`) |
| [`ShutdownLab`](steps/ShutdownLab.java) | `shutdownNow()` hands back queued tasks whose `finally` blocks never run |

## Tests

`java -cp out PoolTest` ([`source/PoolTest.java`](../source/PoolTest.java)) prints:

```text
PASS real TCP saturation and rejection
PASS queued connection executes, worker reuse and recovery
PASS shutdown closes queued and active sockets, registry drained
PASS Callable result and Future failure propagation
```

## Reproducing the chapter

```text
bash scripts/record-chapter06.sh
```

PoolLab and ShutdownLab are deterministic except for the order of the `ran on` lines. The eight-second wait
of Step 2 depends on the two-second header budget and four workers, and is checked as a range.

## Provenance

- Listings 6.1–6.4 are excerpts. [`listings.md`](listings.md) has them as printed.
- `source/PoolServer.java` (94 lines; the excerpts are lines 18–22, 46–54 and 81–90) and
  `source/PoolTest.java` were reconstructed for this edition and await the author's review.
  `PoolTest.until`, `refused` and `response` keep the signatures later test classes call.
- Every program in `steps/` was written for this edition.
- `src/` holds no files: the chapter prints no complete class. The earlier draft's `PoolTest.java` was removed
  from it.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
