# Chapter 14 — Atomic Operations, CAS, AQS and the Java Memory Model

Part III · Correctness under Concurrency · **LoomServer v0.14**

Underneath every lock, latch and semaphore is a compare-and-set loop over a single field and a
queue of waiters. The chapter locates the linearization point of a CAS loop, shows why CAS alone
gives exclusion but no way to wait, takes `LockSupport.park` apart, and builds a small counting
synchronizer on `AbstractQueuedSynchronizer`.

## Sections

14.1 Step 1: What does a successful compare-and-set prove? ·
14.2 Step 2: Is compare-and-set enough to build a lock? · 14.3 Step 3: How does a thread stop running? ·
14.4 Step 4: State, a queue, and parking · 14.5 The vocabulary of non-blocking algorithms ·
14.6 VarHandle, and when not to · 14.7 What this chapter established · 14.8 Reproducing this chapter ·
14.9 Part III in review · 14.10 Exercises · 14.11 References

## What you build

`AdmissionGate` (an AQS `Sync` whose state is the number of free places: two CAS loops,
`tryAcquireShared` and `tryReleaseShared`, the latter throwing `IllegalStateException("over-release")`;
`acquire(Deadline)` is timed and interruptible and hands back a place acquired too late;
`release()`; `available()`). LoomServer v0.14 adds `/gate-work` (two places, 100 ms of work, a 200 ms
wait) and `/gate-stats`. In production, use `Semaphore`.

What still breaks: a correct server can still stop answering — Part IV.

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `AbaLab.java` | the ABA problem with `AtomicReference`, its detection with `AtomicStampedReference`, and exactly one winner from one value |
| `SpinLab.java` | deliberately insufficient: `SpinLock` (Listing 14.1) burns a processor while waiting; the `AdmissionGate` waiter is parked |
| `ParkLab.java` | the rules of `LockSupport.park` and `unpark` (waits capped at 200 ms) |
| `GateLab.java` | `AdmissionGate`: timed refusal, release, over-release, and the capacity invariant under eight virtual threads |

```text
javac -d out source/*.java
javac -cp out -d out chapter14/steps/*.java
java -cp out AbaLab
java -cp out SpinLab
java -cp out ParkLab
java -cp out GateLab
```

AbaLab, ParkLab and the first half of GateLab are deterministic. SpinLab's attempt count and
processor time vary with the machine; the contrast does not. GateLab reports the most threads seen
inside the gate and the recording checks only that it never exceeds two.

## Tests (`source/`)

`LivenessTest` (Part IV) checks the gate under saturation and over-release on both kinds of thread.

## Recording

```text
bash scripts/record-chapter14.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). As in Chapter 13, one `/gate-work`
request precedes the three simultaneous ones. The server step runs `java -cp out LoomServer` once `ResourceRoutes` (Appendix G) is part of
`source/`. Until then `LoomServer.main` serves only the Chapter 4 routes, and the script starts
`scripts/harness/Part3Server.java` instead: the same Part III route handlers, built with the same
classes, served through `LoomServer.handle` with one virtual thread per connection. The transcript
of the server log says which one ran.

## Provenance

- `AdmissionGate.java` is 36 lines, of which lines 8–15 and 16–34 are Listings 14.3 and 14.2; the import,
  field and constructor were reconstructed for this edition.
- The four step programs were written for this edition; Listing 14.1 is lines 14–21 of `SpinLab.java`.
  The VarHandle fragment of section 14.6 is not a complete program and was not executed. Author
  review required.
- The chapter prints no complete class, so `src/` is empty.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
