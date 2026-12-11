# Chapter 13 — Explicit Locks and Advanced Synchronization

Part III · Correctness under Concurrency · **LoomServer v0.13**

A monitor cannot time out, cannot be interrupted while waiting and offers exactly one wait set. The
chapter uses timed and interruptible acquisition against one deadline, waits on a `Condition` in a
predicate loop, and shows read-write downgrading and validated optimistic reads.

## Sections

13.1 Step 1: A lock you can decline · 13.2 Step 2: Waiting for a condition, not for a lock ·
13.3 Step 3: The resource registry · 13.4 Step 4: When most callers only read ·
13.5 What version 0.13 is, and what it is not · 13.6 Reproducing this chapter · 13.7 Exercises ·
13.8 Recall · 13.9 References

## What you build

`ResourceRegistry` (a counter, a `ReentrantLock` and a `Condition`: `acquire(Deadline)` counts the wait
for the lock and every wait for a slot against one budget and re-tests in a loop; `release()` signals
after the change and catches a release with nothing held; `Snapshot(capacity, used)`),
`AdvancedLocks` (`Catalog`: `ReentrantReadWriteLock` with `replaceAndInspect` downgrading;
`Coordinates`: `StampedLock` optimistic `read()` falling back to a read lock) and `LockRoutes`
(`/slot-work`: two slots, 100 ms of work, a 200 ms waiting budget within the connection deadline;
`/slot-stats`). LoomServer v0.13 adds those two routes.

What still breaks: locks, latches and semaphores are still sealed boxes — Chapter 14 opens one.

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `WaitingLab.java` | deliberately insufficient first trial: a thread interrupted while entering `synchronized` keeps waiting; `tryLock()`, `tryLock(300 ms)` and `lockInterruptibly()` |
| `ConditionLab.java` | deliberately broken first half: `if (full) await()` lets two waiters take one slot; `while` does not |
| `ReadWriteLab.java` | the rules of `ReentrantReadWriteLock` and `StampedLock`, asked directly |

```text
javac -d out source/*.java
javac -cp out -d out chapter13/steps/*.java
java -cp out WaitingLab
java -cp out ConditionLab
java -cp out ReadWriteLab
```

ConditionLab and ReadWriteLab are deterministic. WaitingLab and the server run report times that
the recording checks as ranges.

## Tests (`source/`)

`LockTest`:

```text
PASS timed slot admission, wakeup and recovery: platform
PASS interruptible acquisition: platform
PASS downgrade and optimistic snapshots: platform
PASS timed slot admission, wakeup and recovery: virtual
PASS interruptible acquisition: virtual
PASS downgrade and optimistic snapshots: virtual
PASS real TCP slot work and recovery
```

```text
javac --release 21 -Xlint:all -d build source/*.java
java -cp build LockTest
```

## Recording

```text
bash scripts/record-chapter13.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). Before the three simultaneous
`/slot-work` requests the script sends one, so that the first-request warm-up of a fresh JVM is not
mistaken for waiting. The server step runs `java -cp out LoomServer` once `ResourceRoutes` (Appendix G) is part of
`source/`. Until then `LoomServer.main` serves only the Chapter 4 routes, and the script starts
`scripts/harness/Part3Server.java` instead: the same Part III route handlers, built with the same
classes, served through `LoomServer.handle` with one virtual thread per connection. The transcript
of the server log says which one ran.

## Provenance

- `ResourceRegistry.java` is 41 lines, of which lines 14–36 are Listing 13.1; the fields, constructor
  and `snapshot()` were reconstructed for this edition.
- `AdvancedLocks.java` is 41 lines, of which lines 12–20 and 30–39 are Listings 13.2 and 13.3; the
  rest was reconstructed for this edition.
- `LockRoutes.java` and `LockTest` were reconstructed for this edition from the chapter. The three step
  programs were written for this edition. Author review required.
- The chapter prints no complete class, so `src/` is empty.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
