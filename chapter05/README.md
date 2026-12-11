# Chapter 5 — Thread-per-Connection Architecture

Part II · Concurrent Execution · **LoomServer v0.5**

One thread per connection lets slow clients overlap, and the counter they all increment quietly loses
updates.

## Sections

- 5.1 Step 1: What would it take to wait for two clients at once?
- 5.2 Break it: a thousand clients with nothing to say
- 5.3 Break it again: who is counting?
- 5.4 Step 2: How does a socket change hands safely?
- 5.5 What is a waiting thread doing?
- 5.6 Closing, and waiting for the room to empty
- 5.7 What version 0.5 is, and what it is not
- 5.8 Reproducing this chapter
- 5.9 Exercises · 5.10 Recall · 5.11 References

## What was built

Version 0.5, [`source/ConcurrentServer.java`](../source/ConcurrentServer.java): a bounded platform thread per
connection. A `Set<Socket>` of active connections and the `started`/`closed` flags are guarded by one lock;
`admitted` and `rejected` are `AtomicLong` counters. The acceptor registers a socket before starting its
thread, a refused or failed hand-off closes it, `close()` closes the listener and every registered socket,
and `awaitDrained(timeout, unit)` waits for the set to empty.

## Steps

From here on the steps compile against the finished server in `source/`:

```text
javac -d out source/*.java
javac -cp out -d out chapter05/steps/*.java
```

| Program | What it shows |
|---|---|
| [`Step1Sequential`](steps/Step1Sequential.java) `[PORT]` | the starting point: v0.4 (`ManagedServer`) with one thread, where a silent client delays a health check by about two seconds |
| [`Step2ThreadEach`](steps/Step2ThreadEach.java) `[PORT]` | a new platform thread per connection (Listing 5.1); prints the live thread count every 250 connections |
| [`IdleClients`](steps/IdleClients.java) `[N] [PORT]` | opens N silent connections in bursts and holds them until the server gives up on each |
| [`LostUpdateLab`](steps/LostUpdateLab.java) | `plain++` from two threads, a lost update forced with a `CyclicBarrier`, and `incrementAndGet` |
| [`RunConcurrent`](steps/RunConcurrent.java) `[LIMIT] [PORT]` | launches `ConcurrentServer` with a `/stats` route (`admitted=… rejected=… active=…`) |

The servers listen on 8080 unless given a port. The network experiments need `curl` and `nc`; the thread dump
needs `jcmd`.

## Tests

`java -cp out ConcurrentTest` ([`source/ConcurrentTest.java`](../source/ConcurrentTest.java)) prints:

```text
PASS fast HTTP response while slow handler remains blocked
PASS shutdown closes transport; drain waits for handler cooperation
PASS capacity rejection and recovery
PASS forced lost update and atomic correction
```

## Reproducing the chapter

```text
bash scripts/record-chapter05.sh
```

It compiles `source/` and the steps, replays every experiment, writes `steps/transcripts/` and
[`steps/VERIFICATION.md`](steps/VERIFICATION.md), and fails if an observation the text relies on is missing.
Thread counts and the loss in the first counter experiment are observations of one run; the forced loss of
exactly one update and the limit are not. A refused connection may surface in curl as `(52) Empty reply`
or, if the request reached the server first, as `(56) Connection reset`; both are accepted.

## Provenance

- Listings 5.1–5.3 are excerpts. [`listings.md`](listings.md) has them as printed.
- `source/ConcurrentServer.java` (99 lines; the excerpts are lines 39–60 and 74–84) and
  `source/ConcurrentTest.java` were reconstructed for this edition from the chapter and await the author's
  review. `ConcurrentTest.send(Socket, String)` keeps the signature later test classes call.
- Every program in `steps/` was written for this edition. `Step1Sequential` is not named by the chapter;
  it reproduces the opening transcript, which needs the v0.4 server.
- `src/` holds no files: the chapter prints no complete class.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
