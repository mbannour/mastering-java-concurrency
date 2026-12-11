# Chapter 18 — Observability, Diagnostics and Production Reliability

Part IV · Reliability and Performance · **LoomServer v0.18**

At three in the morning the only thing you have is what the server chose to record. The chapter puts a
stopwatch at a named boundary (dispatch), emits one structured log line per dispatch, keeps a bounded
histogram, separates health from readiness, and adds a custom Flight Recorder event.

## Sections

- 18.1 Step 1: Decide where the stopwatch goes
- 18.2 Step 2: Why not keep every latency?
- 18.3 Step 3: Alive is not the same as ready
- 18.4 Step 4: The JVM's own recorder
- 18.5 What version 0.18 is, and what it is not
- 18.6 Reproducing this chapter
- 18.7 Part IV in review
- 18.8 Exercises
- 18.9 References

## What was built

Version 0.18 is `DispatchTelemetry` (`source/DispatchTelemetry.java`, 64 lines):

- `DispatchTelemetry(Consumer<String> sink)`: the sink receives one JSON line per dispatch.
- `HttpResponse track(Router.Handler handler, HttpRequest request)`: times the handler call only
  (queueing, parsing and writing are outside), assigns a server-generated request id, records the status
  (500 if the handler throws), updates the histogram, commits the JFR event and writes the log line; a
  failing sink cannot fail the request (Listing 18.1).
- `synchronized void record(long nanos, int status)` and `synchronized Snapshot snapshot()`: six
  non-cumulative buckets with limits 10, 50, 100, 500 and 1000 ms (exactly 10 ms is in the first),
  `completed`, and `failed` (status 500 or more); `record Snapshot(long completed, long failed, long[]
  buckets)` copies its array in and out (Listing 18.2).
- `void ready(boolean)` (a volatile flag) and `HttpResponse readiness()`: `200 READY` or
  `503 NOT READY`.
- `HttpResponse report()`: `completed=`, `failed=`, `buckets=[...]`, `heap_used=` and
  `platform_threads=` (the last two sampled separately from the histogram).
- `DispatchEvent`: a JFR event `loomserver.Dispatch` with `requestId` and `status`, disabled by default
  (Listing 18.3).

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `Step1Blind.java` | deliberately insufficient: `/health` only; after fast, slow (1.2 s) and failing requests it still says `UP` and has recorded nothing. `java -cp out Step1Blind [port]` |
| `Step2Observable.java` | the same routes wrapped by `track`: JSON log lines on standard output, `/telemetry`, and `/ready` (set after the listener is bound, cleared when shutdown begins). `java -cp out Step2Observable [port]` |
| `HistogramLab.java` | the memory cost of keeping every latency, the bucket boundary, and what a histogram can say about p99 (exact) |
| `JfrLab.java` | records four dispatches (200, 404, 503, 500) with the custom event enabled, writes `dispatch.jfr` to a temporary directory, reads it back and deletes it |

```text
javac -d out source/*.java
javac -cp out -d out chapter18/steps/*.java
java -cp out Step1Blind
java -cp out Step2Observable
java -cp out HistogramLab
java -cp out JfrLab
```

The routes of both servers are `/health`, `/fast`, `/slow` (a dependency that takes 1.2 s) and `/buggy`
(a handler that throws); `Step2Observable` adds `/telemetry` and `/ready`, which are not themselves
tracked. Both default to port 8080, as in the book.

The request ids in the log depend on arrival order. The book's transcript shows request 7 failing and
requests 6 and 8 taking 1.2 s; the paragraph after it says request 6 failed and 7 and 8 were slow. The
recording sends the slow, buggy and slow requests concurrently and checks counts, not ids.

## Tests

The chapter has no test class. Its behaviour is checked by `scripts/record-chapter18.sh`.

## Recording

```text
bash scripts/record-chapter18.sh
```

In the server transcript the timestamps are replaced by `...`; durations vary. The heap and thread-count
lines of `/telemetry` are checked in the raw reply and left out of the transcript, as in the book. The
report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Provenance

- `source/DispatchTelemetry.java`: lines 8–14, 26–37 and 37–57 are Listings 18.3, 18.2 and 18.1; the
  imports, fields, constructor, readiness and `report()` were reconstructed for this edition. Author
  review required.
- The launchers `Step1Blind` and `Step2Observable` were written for this edition; the manuscript's
  `ObservableServer` and `ObservabilityLab` were not among the sources supplied. `JfrLab` and
  `HistogramLab` were also written for this edition. Author review required.
- The chapter prints no complete class, so there is no `src/` directory.
- [`listings.md`](listings.md) holds every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
