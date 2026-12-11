# Chapter 8 — Admission Control, Backpressure and Resource Isolation

Part II · Concurrent Execution · **LoomServer v0.8**

The worker pool has idle threads and the database is collapsing under load. Limiting threads limited the
wrong resource.

## Sections

- (opening) One slow route takes every worker
- 8.1 Step 1: How do you limit the use of one thing?
- 8.2 Step 2: What should happen to the caller who cannot get a permit?
- 8.3 Why 503, and when 429?
- 8.4 Step 3: How do you limit how often, not how many?
- 8.5 How many permits?
- 8.6 What version 0.8 is, and what it is not
- 8.7 Reproducing this chapter
- 8.8 Exercises · 8.9 Recall · 8.10 References

## What was built

Version 0.8: [`source/Bulkhead.java`](../source/Bulkhead.java), a `Semaphore` that decorates a
`Router.Handler`, fails fast with `503 Service Unavailable` / `Resource busy` and releases exactly once in
`finally`; and [`source/TokenBucket.java`](../source/TokenBucket.java), `TokenBucket(capacity, perSecond,
LongSupplier clock)`, whose `synchronized tryTake()` refills on demand and whose `protect(handler)` answers
`429 Too Many Requests`.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter08/steps/*.java
```

| Program | What it shows |
|---|---|
| [`Step1Starved`](steps/Step1Starved.java) `[PORT]` | `DeadlineServer` with three workers and a 1.5 s `/report`: three reports starve `/health` |
| [`SemaphoreLab`](steps/SemaphoreLab.java) | release on the next line leaks permits; release in `finally` does not; an extra release adds capacity |
| [`Step2Bulkhead`](steps/Step2Bulkhead.java) `[PORT]` | `/report` behind `Bulkhead(2)`, `/limited` behind `TokenBucket(3, 2, System::nanoTime)` |
| [`BucketLab`](steps/BucketLab.java) | capacity three, two tokens a second, a clock advanced by hand |

`Step2Bulkhead` reuses `Step1Starved.slowReport`; the steps are compiled together, as the chapter does.

## Tests

`java -cp out AdmissionTest` ([`source/AdmissionTest.java`](../source/AdmissionTest.java)) prints:

```text
PASS real TCP bulkhead rejection, isolated routes and recovery
PASS permit recovery after handler exception
PASS bounded permits and 100 rejections: platform
PASS bounded permits and 100 rejections: virtual
PASS deterministic token refill, burst cap and 429 mapping
PASS concurrent token accounting: 10 of 100 admitted
```

## Reproducing the chapter

```text
bash scripts/record-chapter08.sh
```

SemaphoreLab and BucketLab are deterministic. The two server experiments start three requests together and a
fourth 200 ms later; which report is refused is up to the scheduler, so the output is sorted.

## Provenance

- Listing 8.1 prints lines 5–28 of `Bulkhead.java`, the whole class but its imports; `source/Bulkhead.java` and
  [`src/Bulkhead.java`](src/Bulkhead.java) are that listing verbatim with lines 1–4 (imports and a class
  comment) added. Listing 8.2 is an excerpt; [`listings.md`](listings.md) has both as printed.
- `source/TokenBucket.java` (34 lines; the excerpt is lines 18–28) and `source/AdmissionTest.java` were
  reconstructed for this edition and await the author's review. The constructor matches the call
  `new TokenBucket(5, 2, System::nanoTime)` made by the final route table.
- Every program in `steps/` was written for this edition. The capacity of three for `/limited` comes from the
  chapter's `200 200 200 429 429`. The earlier draft's `ResourceRoutes.java` and `TokenBucket.java` were removed
  from `src/`; the final `ResourceRoutes` belongs to a later part.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
