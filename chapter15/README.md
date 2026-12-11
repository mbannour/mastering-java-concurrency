# Chapter 15 — Deadlocks, Livelocks, Starvation and Liveness

Part IV · Reliability and Performance · **LoomServer v0.15**

A server that preserves every invariant, contains no bug you can point at, and still completes no
requests. The chapter separates safety from liveness, breaks circular wait with one global lock order,
reproduces the thread-starvation deadlock that no lock detector reports, and shows that polite retries
can livelock.

## Sections

- 15.1 Step 1: Why it happens, and the one condition you can remove
- 15.2 Step 2: A deadlock with no locks
- 15.3 Step 3: Busy, and going nowhere
- 15.4 Step 4: Finding it in a running server
- 15.5 The server
- 15.6 What version 0.15 is, and what it is not
- 15.7 Reproducing this chapter
- 15.8 Exercises
- 15.9 Recall
- 15.10 References

## What was built

Version 0.15 adds `OrderedLedger` (`source/OrderedLedger.java`, 32 lines): two accounts, one
`ReentrantLock` each, and `transfer(int from, int to, long amount, Deadline d)`, which always takes lock 0
and then lock 1, each with a timed `tryLock` against the same deadline, and checks the balance while
holding both. `snapshot()` returns `record Snapshot(long first, long second)` under the same order.

The final blocking server (`java -cp out LoomServer`, Appendix G's `main` with `ResourceRoutes`) exposes
the ledger as a demonstration of the ordering: `GET /ledger`, `POST /ledger/forward` and
`POST /ledger/reverse` (one unit each way, 200 ms budget, `503 Transfer unavailable` on timeout).

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `DeadlockLab.java` | deliberately broken: source-then-destination locking deadlocks on platform and on virtual threads; `ThreadMXBean.findDeadlockedThreads` names the platform cycle and reports nothing for the virtual one. The second lock is taken with `lockInterruptibly`, so the lab ends each deadlock by interrupting |
| `OrderLab.java` | `OrderedLedger`: 100,000 transfers each way all finish and the total stays 2,000 |
| `StarvedPoolLab.java` | deliberately broken first half: a task waits for a task queued to its own one-worker pool and gives up after 500 ms; no lock, so the detector reports nothing. A second worker removes the cycle |
| `LivelockLab.java` | deliberately insufficient first line: `tryLock` retries in opposite order, kept in step by a barrier, complete nothing; one lock order completes every round |

```text
javac -d out source/*.java
javac -cp out -d out chapter15/steps/*.java
java -cp out DeadlockLab
java -cp out OrderLab
java -cp out StarvedPoolLab
java -cp out LivelockLab
java -cp out LoomServer
```

All four programs force their interleaving with barriers. Their output is exact except the number of
transfers in OrderLab that found an empty source account. On JDK 21 and on JDK 25 (25.0.5.1 was checked)
the detector reports `nothing` for the virtual-thread cycle.

## Test (`source/`)

`LivenessTest` (five PASS groups):

```text
PASS AQS timeout, recovery and over-release detection
PASS AQS capacity and ordered ledger: platform
PASS AQS capacity and ordered ledger: virtual
PASS worker starvation reproduced with bounded wait and recovery
PASS platform lock cycle detected and interrupted for cleanup
```

It also covers Chapter 14's `AdmissionGate`. The lock-cycle group polls the detector (there is no event
to wait for), then interrupts both threads and checks that both ended and both locks are free.

## Recording

```text
bash scripts/record-chapter15.sh
```

It compiles `source/` and the steps, runs the four programs, starts `LoomServer` on a free port and
replays the three ledger requests, then writes `steps/transcripts/` and
[`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Provenance

- `source/OrderedLedger.java`: lines 7–23 are Listing 15.1; the imports, fields and `snapshot()` were
  reconstructed for this edition. Author review required.
- `source/LivenessTest.java` was reconstructed for this edition from the chapter's description; the book
  does not print it. Author review required.
- The four step programs were written for this edition. Author review required.
- The chapter prints no complete class, so there is no `src/` directory.
- [`listings.md`](listings.md) holds every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
