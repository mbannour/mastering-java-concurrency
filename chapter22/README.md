# Chapter 22 — Project Loom and Virtual Threads

Part VI · Modern Java and Project Loom · **LoomServer v0.22**

Blocking a thread used to be the expensive thing you designed around. Make it cheap, and every limit you
removed reappears somewhere else. Version 0.22 runs the blocking code of Part II on one virtual thread per
connection and moves the limits to the resources that are really scarce.

## Sections

- 22.1 Step 1: What they are for, exactly
- 22.2 Step 2: When a virtual thread cannot let go
- 22.3 Step 3: The limit that the pool was quietly providing
- 22.4 Step 4: The server
- 22.5 What version 0.22 is, and what it is not
- 22.6 Reproducing this chapter
- 22.7 Exercises
- 22.8 Recall
- 22.9 References

## What was built

Version 0.22, `VirtualServer` (`source/VirtualServer.java`, 90 lines): a loopback `ServerSocket` whose
accept loop takes a ten-second `Deadline` per connection, admits it under a short monitor only while fewer
than `capacity` connections are active (refusals are closed and counted), and hands it to a thread-per-task
executor of virtual threads named `loom-vt-0`, `loom-vt-1`, … . Each virtual thread runs Chapter 4's
blocking `LoomServer.handle(socket, router, deadline, this::stopping)` and deregisters its socket in
`finally`. `close()` is immediate, not Chapter 7's graceful drain: it closes the listener and every active
socket and calls `shutdownNow()`.

API: `VirtualServer(int port, Router router, int capacity)`, `int port()`, `void run()`, `void close()`,
`boolean awaitTermination(long, TimeUnit)` (the virtual-thread executor), `boolean stopping()`,
`int rejected()`, `int activeConnections()`, and `main`: `java -cp out VirtualServer [port] [capacity]`
(defaults 8080 and 128).

`VirtualThreadLab` (`source/VirtualThreadLab.java`) is the author's small task experiment of Step 1:
`trial(virtual, count, workers, millis)` returns elapsed time, completed tasks and peak concurrency; its
`main` prints the CSV.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter22/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `ManyThreadsLab` | 2,000 platform, 2,000 and 100,000 virtual threads sleeping one second, and the JVM's platform-thread count meanwhile | `java -cp out ManyThreadsLab` |
| `VirtualThreadLab` (in `source/`) | 128 waits of 40 ms: eight platform workers versus a virtual thread each | `java -cp out VirtualThreadLab` |
| `PinningLab` | Eight sleepers holding their own lock on two carriers: `synchronized` pins on Java 21, not on Java 24+ | `java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab` |
| `FunnelLab` | 1000 virtual threads reach a dependency all at once unless a `Semaphore(8)` stands in between | `java -cp out FunnelLab` |
| `IdleClients` | Chapter 5's silent clients, reused against VirtualServer | `java -cp out IdleClients 1000 [port]` |

Run `PinningLab` again with `$JAVA25_HOME/bin/java` (same class files) to see the Java 25 half.

## Test

`VirtualServerTest` in `source/` (three PASS groups):

```text
PASS virtual HTTP handler and independent progress
PASS virtual admission refusal and shutdown cleanup
PASS comparative task laboratory accounting
```

It parks a handler on a latch and checks that `/health` is answered meanwhile on another `loom-vt-`
virtual thread; fills a capacity of one (after waiting for the previous connection's deregistration),
checks that the next connection is closed unanswered and counted, and that `close()` interrupts the
handler, closes its socket, drains the registry and stops accepting; and checks `VirtualThreadLab`'s
accounting (completed counts, a platform peak of at most eight, four rounds of 20 ms at least).

## Reproducing

```text
bash scripts/record-chapter22.sh
JAVA25_HOME=/path/to/jdk-25 bash scripts/record-chapter22.sh   # also records PinningLab on Java 25
```

Times are rounded to a tenth of a second and asserted as ranges; thread counts include the JVM's own
threads and are asserted only as "a few tens". PinningLab's `synchronized` line is checked against the
release it ran on: about 2.0 s before Java 24, about 0.5 s from Java 24 on (JEP 491). When `java` is
JDK 25 the script records that half only; with JDK 21 and `JAVA25_HOME` it records both. Until
`ResourceRoutes` (Part IV) is in `source/`, `VirtualServer.main` serves Chapter 4's routes only, and the
script runs the same `VirtualServer` through `scripts/harness/Part6VirtualServer.java`, which adds
`ResourceRoutes`' `/report` (a 250 ms report behind a `Bulkhead(2)`); it switches to `java VirtualServer`
by itself once `ResourceRoutes.class` exists.

## Provenance

- `source/VirtualServer.java` was **reconstructed for this edition**: the book prints two excerpts
  (Listings 22.1 and 22.2), placed verbatim at the line numbers their captions give (lines 39–53 and 57–63
  of 90); the rest follows an earlier draft of the manuscript. Author review required.
  `src/VirtualServer.java` is a copy of it for this chapter. Its `main` carries an `INTEGRATION` marker:
  with `ResourceRoutes` it becomes `new VirtualServer(port, ResourceRoutes.create(dashboard), cap)` inside
  a `try` that also owns a `Dashboard`.
- `source/VirtualThreadLab.java` is not printed in this edition (only its output); it follows the earlier
  draft of the manuscript. Author review required.
- `source/VirtualServerTest.java` was written for this edition from section 22.6 and Appendix D; as
  Appendix D records, it waits for the previous connection's deregistration before filling capacity.
- Every program in `steps/` was written for this edition. `IdleClients.java` is a copy of
  `chapter05/steps/IdleClients.java`.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
