# Chapter 16 — Performance, Scalability and Contention

Part IV · Reliability and Performance · **LoomServer v0.16**

Before optimising anything: which number are you measuring, and across which boundary does it start
and stop? The chapter separates cold from warm, mean from percentiles, closed-loop from open-loop load,
and runs a fixed-work experiment that reports ranges instead of speed-ups.

## Sections

- 16.1 Step 1: One number hides the others
- 16.2 Step 2: Three models worth carrying in your head
- 16.3 Step 3: Measure the counters and the server
- 16.4 Step 4: What a trustworthy benchmark needs
- 16.5 What this chapter established
- 16.6 Reproducing this chapter
- 16.7 Exercises
- 16.8 References

## What was built

No server code changed: version 0.16 is version 0.15 with a way to measure it. `PerformanceLab`
(`source/PerformanceLab.java`, 111 lines) provides:

- `static long percentile(long[] samples, double p)`: nearest rank, input left untouched (Listing 16.1).
- `static Result counter(int workers, int iterations, boolean striped)`: one shared `AtomicLong` or
  `LongAdder`, threads started before timing begins, exact total checked.
- `static Result http(int workers, int clients, int perClient)`: a real `DeadlineServer` serving
  `/health`, closed-loop clients on a new connection per request, every reply checked, then drained with
  no refusal, expiry or leaked socket.
- `record Result(long count, long elapsed, long[] samples)` and `main`, which prints raw CSV: both counters
  at 1, 2, 4 and 8 threads (250,000 increments each, one warm-up run first) and the server at 1, 4 and 8
  workers (8 clients, 400 requests), three trials each.

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `MeasureLab.java` | deliberately insufficient first half: one call timed cold and again warm; then a hundred request times as mean, median, p95 and p99 (exact) |
| `ModelLab.java` | Amdahl's Law, Little's Law, and coordinated omission in a 1 s stall: 101 closed-loop samples versus 200 measured from their due time (exact) |
| `Summarise.java` | reduces PerformanceLab's CSV to lowest, median and highest per configuration |

```text
javac -d out source/*.java
javac -cp out -d out chapter16/steps/*.java
java -cp out MeasureLab
java -cp out ModelLab
java -cp out PerformanceLab | java -cp out Summarise
```

ModelLab and the percentile half of MeasureLab are arithmetic and exact. Everything else is a timing on
one machine: expect the same shape and different numbers.

## Test (`source/`)

`PerformanceTest` (three PASS groups) checks the percentile helper and that both experiments produce
exact totals and complete responses. It deliberately asserts nothing about speed.

```text
PASS nearest-rank percentiles and input preservation
PASS counter lab exact totals
PASS TCP performance lab complete responses and cleanup
```

## Recording

```text
bash scripts/record-chapter16.sh
```

The script checks the exact lines and the shape of the timing lines. PerformanceLab's raw output is
kept beside the summary as `steps/transcripts/performance-lab.csv`. The report is
[`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Not included

Section 16.4 mentions a separate optional JMH Maven project. The chapter does not say where it lives,
and its build and results are unverified in the book, so this repository does not include one.

## Provenance

- `source/PerformanceLab.java`: lines 12–18 are Listing 16.1; the rest was reconstructed for this
  edition from the chapter's description. Author review required.
- `source/PerformanceTest.java` was reconstructed for this edition. Author review required.
- The three step programs were written for this edition. Author review required.
- The chapter prints no complete class, so there is no `src/` directory.
- [`listings.md`](listings.md) holds every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
