# Chapter 17 — Testing Concurrent Programs

Part IV · Reliability and Performance · **LoomServer v0.17**

A race that fails one run in ten thousand is not something a passing test can rule out. The chapter
forces the interleaving instead of hoping for it: invariants as oracles, latches instead of sleeps,
barriers and phasers to hold the door open, and failure injection over real TCP.

## Sections

- 17.1 Step 1: Decide what "correct" means first
- 17.2 Step 2: Never wait with sleep
- 17.3 Step 3: Three tools for holding the door
- 17.4 Step 4: Break it on purpose, through the front door
- 17.5 Step 5: What these techniques cannot do
- 17.6 What this chapter established
- 17.7 Reproducing this chapter
- 17.8 Exercises
- 17.9 Recall
- 17.10 References

## What was built

Version 0.17 is `ConcurrencyTestingLab` (`source/ConcurrencyTestingLab.java`, 104 lines), one of the
regression classes. It has no fault-injection endpoint in the CLI server; the faults live in the test.

- `race(boolean virtual)`: a `CyclicBarrier` between read and write produces the lost update (101), then
  `incrementAndGet` repairs it (102), on platform and on virtual threads (Listing 17.1).
- `phases(boolean virtual)`: a `Phaser` lines four workers up a hundred times against an
  `AdmissionGate(2)`; at most two inside, 400 admissions, every place returned. The peak is reported,
  not asserted.
- `fault()`: a `DeadlineServer` with a `Bulkhead(1)` and `RequestMetrics`; over real TCP the first
  `/fault` request is held inside the handler, a second gets 503, the first then throws and its client
  gets 500, a third gets `recovered`; then every counter is audited and the server drained
  (Listing 17.2). It uses `CacheTest.request(DeadlineServer, String)`.

```text
PASS controlled split update and atomic repair: false
PASS 100 phased rounds, 400 admissions, capacity and cleanup: false, peak=2
PASS controlled split update and atomic repair: true
PASS 100 phased rounds, 400 admissions, capacity and cleanup: true, peak=2
PASS real TCP injected failure, overload, permit and metrics recovery
```

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `LuckyTestLab.java` | deliberately insufficient (first two tests): Chapter 10's check-then-act registry, capacity 100, tested sequentially, by stress, and with two threads held at a barrier through a test hook that does nothing in production; twenty runs each |
| `SleepTestLab.java` | deliberately broken first test: sleeping 50 ms fails against a correct `Semaphore` whose worker needs 100 ms; waiting for the worker's latch passes |

```text
javac -d out source/*.java
javac -cp out -d out chapter17/steps/*.java
java -cp out LuckyTestLab
java -cp out SleepTestLab
java -cp out ConcurrencyTestingLab
```

SleepTestLab and the sequential and forced lines of LuckyTestLab are deterministic. The stress line is
not, by design: its count changes from run to run and may be zero.

## JCStress

`source/jcstress-lab/` holds `SplitUpdate.java` (the book's listing, verbatim) and `AtomicUpdate.java`
(written for this edition from the chapter's description), with setup instructions. They need the
JCStress harness, so neither CI nor any script here compiles them; they were not compiled or executed for
this edition and no JCStress results are claimed. See [`../source/jcstress-lab/README.md`](../source/jcstress-lab/README.md).

## Recording

```text
bash scripts/record-chapter17.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Provenance

- `source/ConcurrencyTestingLab.java`: lines 12–31 and 84–94 are Listings 17.1 and 17.2; the rest was
  reconstructed for this edition. Author review required.
- `source/CacheTest.java` gained `request(DeadlineServer, String)`, which Listing 17.2 calls.
- The two step programs and `AtomicUpdate.java` were written for this edition. Author review required.
- The only complete listing, `SplitUpdate.java`, cannot compile without JCStress, so it is in
  `source/jcstress-lab/` and there is no `src/` directory.
- [`listings.md`](listings.md) holds every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
