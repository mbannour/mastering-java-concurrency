# Chapter 20 — Reactor Pattern and Event-Driven Architecture

Part V · Non-blocking Networking · **LoomServer v0.20**

The event loop must never block, yet some handlers must. Version 0.20 sends slow work to a bounded worker
pool and takes the results back through one mailbox, without ever letting a worker touch a connection.

## Sections

- 20.1 Step 1: Who is allowed to touch what?
- 20.2 Step 2: The loop, revised
- 20.3 Step 3: Backpressure
- 20.4 Step 4: The reply nobody is waiting for
- 20.5 Step 5: Stopping
- 20.6 What version 0.20 is, and what it is not
- 20.7 Reproducing this chapter
- 20.8 Exercises
- 20.9 Recall
- 20.10 References

## What was built

Version 0.20, `ReactorServer` (`source/ReactorServer.java`, 217 lines): Chapter 19's loop plus a `/work`
route whose `Callable<String>` runs on a fixed pool of `threads` workers with a queue of `queue` slots.
A `Semaphore` of `threads + queue` reservations is taken before submission and released only when the
loop consumes the result; completions travel back as immutable `Completion(key, response, head)` records
through an `ArrayBlockingQueue` of the same size, published under the `mailbox` lock before
`selector.wakeup()`. The loop drains at most sixteen per pass, counts results for expired or closed
connections as stale and drops them, and answers 503 when no reservation is free.

API: `ReactorServer(int port, int capacity, long millis, int threads, int queue, Callable<String> work)`,
`int port()`, `void run()`, `void close()` (stops the loop and shuts the pool down),
`boolean awaitTermination(long, TimeUnit)` (the loop), `boolean awaitWorkers(long, TimeUnit)` (the pool),
`int staleCompletions()`, `int availableReservations()`, and `main`:
`java -cp out ReactorServer [port]` (capacity 128, five-second budget, two workers, four queue slots,
`/work` sleeps 100 ms).

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter20/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `Step1Inline` | Deliberately broken: a one-second handler on the loop makes `/health` wait | `java -cp out Step1Inline [port]` |
| `RunReactor` | Version 0.20 with the chapter's one-second `/work` | `java -cp out RunReactor [port]` |
| `StaleLab` | A late result is counted stale; its reservation is held until then (exact output) | `java -cp out StaleLab` |

`Step1Inline` is a simplified loop (no deadlines, no limits, no partial-write state) and must not be reused.

## Test

`ReactorTest` in `source/` (two PASS groups):

```text
PASS reactor offload, health progress, bounded rejection and failure recovery
PASS expired connection retains reservation until late completion is discarded
```

It holds work open with latches to prove that `/health` completes during `/work`, and checks rejection,
failure isolation, stale completions and shutdown of both the loop and the pool.

## Reproducing

```text
bash scripts/record-chapter20.sh
```

Times are rounded to a tenth of a second, as in the book, and asserted as ranges. StaleLab is its own
client and its counts are exact. The eight-request transcript is sorted by time and summarised by the
script from curl's own output.

## Provenance

- `source/ReactorServer.java` was **reconstructed for this edition**: the book prints three excerpts
  (Listings 20.1 to 20.3), placed verbatim at the line numbers their captions give (lines 114–142, 146–162
  and 171–176 of 217). Author review required. `src/ReactorServer.java` is a copy of it for this chapter.
- `source/ReactorTest.java` was written for this edition from section 20.7's description.
- Every program in `steps/` was written for this edition.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
