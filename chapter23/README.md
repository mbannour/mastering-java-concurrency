# Chapter 23 — Structured Concurrency

Part VI · Modern Java and Project Loom · **LoomServer v0.23**

A request forks subtasks and one of them fails immediately. Version 0.23 gives the family of tasks one
owner, one deadline and one exit that waits for everyone: no orphans, errors upwards, cancellation
downwards, built from Java 21's stable APIs.

## Sections

- 23.1 Step 1: The rule
- 23.2 Step 2: Building it from stable parts
- 23.3 Step 3: On the server
- 23.4 Step 4: The purpose-built API, and why it is version-specific
- 23.5 What version 0.23 is, and what it is not
- 23.6 Reproducing this chapter
- 23.7 Exercises
- 23.8 Recall
- 23.9 References

## What was built

Version 0.23:

- `RequestScope` (`source/RequestScope.java`, 33 lines): `static Pair fetch(Callable<String> profile,
  Callable<String> activity, Deadline deadline) throws InterruptedException, ExecutionException,
  TimeoutException`, returning `record Pair(String profile, String activity)`. Both children run on a
  virtual-thread-per-task executor behind an `ExecutorCompletionService`; results (`Result(index, value)`)
  are taken in completion order under one deadline, the first failure is rethrown at once, every child is
  cancelled with interruption in `finally`, and the executor's `close()` waits until both have really ended.
- `StructuredServer` (`source/StructuredServer.java`, 36 lines): `static Router routes(Callable<String>
  profile, Callable<String> activity, int capacity, long timeoutMillis)` with `/health` and `/overview`
  behind a `Semaphore(capacity)` (503 when full; 504 on timeout, 502 on a failed child, 503 if
  interrupted), and `main`: `java -cp out StructuredServer [port]` (80 ms profile, 120 ms activity,
  eight scopes, 750 ms budget, on `VirtualServer` with capacity 128).

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter23/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `OrphanLab` | Deliberately insufficient: ordered `get()` learns of a failure late; checking the failing task first leaves an orphan running | `java -cp out OrphanLab` |
| `ScopeLab` | `RequestScope.fetch` when both succeed, when one fails, and when both outlast the budget, with children still running and interrupted | `java -cp out ScopeLab` |

The version-specific programs are in `source/preview/` (see its README):

```text
javac --enable-preview --release 21 -d out21 source/preview/java21/Preview21.java              # JDK 21
java --enable-preview -cp out21 Preview21
$JAVA25_HOME/bin/javac --enable-preview --release 25 -d out25 source/preview/java25/Preview25.java
$JAVA25_HOME/bin/java --enable-preview -cp out25 Preview25
```

## Test

`StructuredTest` in `source/` (four PASS groups):

```text
PASS structured fan-out returns both subtask results
PASS structured subtasks execute on virtual threads
PASS structured failure cancels the sibling and fails fast
PASS structured deadline bounds the whole fan-out
```

With barriers and latches rather than sleeps it checks that both children overlap and their results land
in their own slots (also over TCP on `/overview`); that each child runs on its own virtual thread; that a
failing child interrupts a sibling that would otherwise block forever, the cause is preserved, no child is
still running when `fetch` returns, and `/overview` answers 502; that a 200 ms budget interrupts both
children and throws `TimeoutException`, that an expired budget starts nothing, that `/overview` answers 504
on timeout; and that one admission slot refuses a second scope with 503 and recovers.

## Reproducing

```text
bash scripts/record-chapter23.sh
JAVA25_HOME=/path/to/jdk-25 bash scripts/record-chapter23.sh   # also records Preview25
```

Times are rounded to a tenth of a second and asserted as ranges; the interruption counts are exact.
`Preview21` is recorded when `java` is JDK 21, `Preview25` when `java` is JDK 25 or `JAVA25_HOME` is set;
with both, the script also records that `Preview21` does not compile on JDK 25. ScopeLab makes one silent
warm-up call so that class loading does not land in the first timing.

## Provenance

- `source/RequestScope.java` and `source/StructuredServer.java` were **reconstructed for this edition**:
  the book prints Listing 23.1 (lines 9–31 of 33) and Listing 23.2 (lines 9–25 of 36), placed verbatim at
  those line numbers; the rest follows an earlier draft of the manuscript. Author review required.
  `src/` holds copies of both for this chapter.
- `source/preview/java21/Preview21.java` and `source/preview/java25/Preview25.java` are the book's
  programs, verbatim.
- `source/StructuredTest.java` was written for this edition (Appendix D).
- Every program in `steps/` was written for this edition.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
