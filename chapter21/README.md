# Chapter 21 — Asynchronous I/O, Backpressure and Networking Design Trade-offs

Part V · Non-blocking Networking · **LoomServer v0.21**

The third way to wait: hand the operation to the provider, say what to call when it has finished, and
return. A connection's state is confined not to a thread but to a chain of operations, passed like a baton.

## Sections

- 21.1 Step 1: The pieces
- 21.2 Step 2: A baton, not a thread
- 21.3 Step 3: State that really is shared
- 21.4 Step 4: The server
- 21.5 The price
- 21.6 What version 0.21 is, and what it is not
- 21.7 Reproducing this chapter
- 21.8 Part V in review
- 21.9 Exercises
- 21.10 Recall
- 21.11 References

## What was built

Version 0.21, `AioServer` (`source/AioServer.java`, 172 lines): an `AsynchronousServerSocketChannel` in an
`AsynchronousChannelGroup` of `threads` platform threads named `aio-0`, `aio-1`, …; one accept outstanding
at a time, re-armed only after admission; the connection set guarded by a short monitor (capacity checked
and acted on together, refusals counted); one read or one write outstanding per connection, each submitted
with the connection's remaining budget as its timeout; and a `finish()` made idempotent with an
`AtomicBoolean`. Stopping is `group.shutdownNow()`: every pending operation fails and each chain retires
through `failed`.

API: `AioServer(int port, int threads, int capacity, long millis)`, `int port()`, `void start()`,
`void close()`, `boolean awaitTermination(long, TimeUnit)` (the group), `int active()`, `long rejected()`,
and `main`: `java -cp out AioServer [port]` (two threads, capacity 128, five-second budget).

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter21/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `CompletionLab` | Submission returns at once; ReadPendingException; completion on a group thread; a timed read fails | `java -cp out CompletionLab` |
| `RunAio` | Version 0.21 with room for a thousand idle clients | `java -cp out RunAio [port]` |
| `IdleClients` | Chapter 5's silent clients, reused | `java -cp out IdleClients 1000 [port]` |

## Test

`AioTest` in `source/` (four PASS groups):

```text
PASS AIO fragmented header, independent progress, HEAD and invalid request
PASS AIO capacity refusal, EOF retirement and readmission
PASS AIO incomplete request timeout and recovery
PASS AIO shutdown closes pending reads and terminates group
```

It sends requests one byte at a time and checks admission, timeouts and shutdown over real sockets.

## Reproducing

```text
bash scripts/record-chapter21.sh
```

CompletionLab's lines are deterministic apart from which of the two group threads runs the handler, and
its times are rounded to the nearest 100 ms. The thread count of the whole JVM varies by a few; the count
of `aio-` threads is exactly two.

## Provenance

- `source/AioServer.java` was **reconstructed for this edition**: the book prints four excerpts (Listings
  21.1 to 21.4), placed verbatim at the line numbers their captions give (lines 55–68, 92–99, 99–106 and
  106–119 of 172). Author review required. `src/AioServer.java` is a copy of it for this chapter.
- `source/AioTest.java` was written for this edition from section 21.7's description.
- Every program in `steps/` was written for this edition. `IdleClients.java` is a copy of
  `chapter05/steps/IdleClients.java`.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
