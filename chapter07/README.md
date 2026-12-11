# Chapter 7 — Cancellation, Deadlines and Graceful Shutdown

Part II · Concurrent Execution · **LoomServer v0.7**

The client hung up ten seconds ago. Why is a worker thread still computing its reply, and holding a
database permit while it does?

## Sections

- 7.1 Step 1: How do you ask a thread to stop?
- 7.2 Step 2: Does a cancelled Future mean the work has stopped?
- 7.3 Step 3: How long may a whole request take?
- 7.4 Break it: a request that waited too long to be worth serving
- 7.5 Step 4: How do you stop a server without dropping its work?
- 7.6 What version 0.7 is, and what it is not
- 7.7 Reproducing this chapter
- 7.8 Exercises · 7.9 Recall · 7.10 References

## What was built

Version 0.7: [`source/Deadline.java`](../source/Deadline.java) (Listing 7.1, shared with Part I) and
[`source/DeadlineServer.java`](../source/DeadlineServer.java). `DeadlineServer(port, router, workers, queue,
queueMillis, connectionMillis)` starts a queue deadline and a connection deadline at `accept()`, before the
connection can wait; a worker that finds either expired closes the socket without parsing it and counts an
expiry (lazy expiration). The connection deadline is passed to `LoomServer.handle`, together with
`draining()`, so no keep-alive continues during a drain. Shutdown has two phases: `beginDrain()` closes the
listener and calls `pool.shutdown()`; `shutdownGracefully(grace, force)` drains, then escalates to `close()`
(close every socket, `shutdownNow()`, deregister tasks that never ran), and returns `false` if work is still
running after the force period.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter07/steps/*.java
```

| Program | What it shows |
|---|---|
| [`InterruptLab`](steps/InterruptLab.java) | five tasks, each interrupted once; two of them are still running half a second later |
| [`FutureLab`](steps/FutureLab.java) | a timed `get` gives up while the task carries on; a cancelled `Future` is done while the task still cleans up |
| [`BudgetLab`](steps/BudgetLab.java) | timeouts per stage add up; one shared `Deadline` does not |
| [`RunDeadline`](steps/RunDeadline.java) `[QUEUE_MILLIS] [PORT]` | launches `DeadlineServer` with one worker and a `/stats` route (`expired=… rejected=…`) |
| [`DrainLab`](steps/DrainLab.java) | `shutdownGracefully` with a handler that finishes, one that stops when interrupted, and one that ignores interruption |

## Tests

`java -cp out CancellationTest` ([`source/CancellationTest.java`](../source/CancellationTest.java)) prints:

```text
PASS stale queued connection closed without dispatch
PASS graceful drain preserves accepted work
PASS escalation closes active and queued sockets
PASS Future cancellation and independent cleanup observation
PASS expired deadline cannot reset stage budget
```

## Reproducing the chapter

```text
bash scripts/record-chapter07.sh
```

The three laboratories need no network and bound every wait; their timings are checked within a tolerance.
The queue experiments rest on the two-second header budget. The `false` of the last DrainLab scenario takes
one second by construction.

## Provenance

- Listing 7.1 (`Deadline`) is complete and is used verbatim in `source/` and [`src/Deadline.java`](src/Deadline.java).
  Listings 7.2 and 7.3 are excerpts; [`listings.md`](listings.md) has all three as printed.
- `source/DeadlineServer.java` (133 lines; the excerpts are lines 78–87 and 100–112) and
  `source/CancellationTest.java` were reconstructed for this edition and await the author's review. The
  constructor matches the one Appendix G's `LoomServer.main` calls. If the accept loop fails for a reason
  other than shutdown, `run()` ends with `beginDrain()`, so accepted work may still finish.
- Every program in `steps/` was written for this edition. The earlier draft's `CancellationTest.java` was
  removed from `src/`.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
