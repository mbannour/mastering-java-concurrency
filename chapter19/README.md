# Chapter 19 — Java NIO and Non-blocking Networking

Part V · Non-blocking Networking · **LoomServer v0.19**

A waiting connection no longer holds a thread. One selector thread accepts, reads and writes every
connection; a half-read request lives in a `ByteBuffer` attached to its key, and a half-written response
lives in another.

## Sections

- 19.1 Step 1: Readiness, not completion
- 19.2 Step 2: Where do half-read bytes live?
- 19.3 Step 3: The write that did not finish
- 19.4 Step 4: A connection becomes a state machine
- 19.5 The price
- 19.6 What version 0.19 is, and what it is not
- 19.7 Reproducing this chapter
- 19.8 Exercises
- 19.9 References

## What was built

Version 0.19, `NioServer` (`source/NioServer.java`, 137 lines): a single-owner selector loop on loopback,
one GET or HEAD request per connection, headers bounded by `HttpParser.HEADER_LIMIT`, one deadline per
connection enforced by a sweep after every `select(50)`, at most sixteen accepts per pass, and
position-tracked writes through `writePending`. It reuses Part I's `HttpParser`, `FrameReader`,
`HttpRequest` and `HttpResponse` unchanged; the parser only ever reads bytes already in memory.

API: `NioServer(int port, int capacity, long millis)`, `int port()`, `void run()` (the event loop, once),
`void close()` (sets the volatile `stopping` flag and wakes the selector; safe from any thread),
`boolean awaitTermination(long, TimeUnit)`, `static boolean writePending(WritableByteChannel, ByteBuffer)`,
and `main`: `java -cp out NioServer [port]` (capacity 128, five-second budget).

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter19/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `Step1Selector` | One thread accepts a thousand connections; it answers nobody | `java -cp out Step1Selector [port]` |
| `IdleClients` | Chapter 5's silent clients, reused | `java -cp out IdleClients 1000 [port]` |
| `BufferLab` | position, limit and capacity through flip, compact and clear (exact output) | `java -cp out BufferLab` |
| `ShortWriteLab` | A non-blocking write of 8 MiB is partial, then 0; keeping the buffer repairs it | `java -cp out ShortWriteLab` |
| `RunNio` | Version 0.19 with room for a thousand idle clients | `java -cp out RunNio [port]` |

Every program defaults to port 8080, as in the book; the recording script passes a free port.

## Test

`NioTest` in `source/` (four PASS groups):

```text
PASS partial and zero writes preserve output cursor
PASS real TCP fragmented request, independent progress, HEAD and invalid header
PASS idle connection deadline and subsequent recovery
PASS reactor shutdown and termination
```

The first group drives `writePending` with a channel that accepts one byte at a time and refuses every
other call, which makes the short-write case deterministic.

## Reproducing

```text
bash scripts/record-chapter19.sh
```

It compiles `source/` and the steps, replays every experiment on free loopback ports, writes
`steps/transcripts/` and `steps/VERIFICATION.md`, and fails if an observation the chapter relies on is
missing. BufferLab is exact. ShortWriteLab's byte counts depend on the operating system's socket buffers;
the script checks the shape (partial writes, then 0, then every byte delivered), not the numbers. On some
Linux kernels the first refusal comes after two or three partial writes rather than one, and the program
prints each of them. Thread counts include the JVM's own threads and vary by a few.

## Provenance

- `source/NioServer.java` was **reconstructed for this edition**: the book prints four excerpts of it
  (Listings 19.1 to 19.4). The reconstruction places each excerpt verbatim at the line numbers its caption
  gives (lines 17–22, 58–70, 91–94 and 98–115 of 137); everything else was written to the behaviour the
  chapter describes. Author review required. `src/NioServer.java` is a copy of it for this chapter.
- `source/NioTest.java` was written for this edition from section 19.7's description.
- Every program in `steps/` was written for this edition. `IdleClients.java` is a copy of
  `chapter05/steps/IdleClients.java`.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
