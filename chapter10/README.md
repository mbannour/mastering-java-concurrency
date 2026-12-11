# Chapter 10 — Thread Safety, Race Conditions and Shared State

Part III · Correctness under Concurrency · **LoomServer v0.10**

Every operation on the shared map is atomic, and the program is still wrong. The chapter separates
a data race from a race condition, picks `volatile`, `synchronized`, `AtomicLong` or `LongAdder`
by the invariant being protected, and gives the server metrics whose rule always holds and a
session registry whose capacity decision is atomic.

## Sections

10.1 Step 1: What does the language promise? · 10.2 Step 2: One field, or a rule between fields? ·
10.3 Step 3: Is a thread-safe collection enough? · 10.4 Step 4: Can it be done without a lock? ·
10.5 The server · 10.6 What version 0.10 is, and what it is not · 10.7 Reproducing this chapter ·
10.8 Exercises · 10.9 Recall · 10.10 References

## What you build

`MaintenanceSignal` (one independent volatile flag), `SynchronizedCounter` (write and read under
one monitor), `RequestMetrics` (started/active/completed/failed under one monitor, a consistent
`Snapshot` record, a `LongAdder` of observations, and `track(handler, request)`, which
`Router.Builder.metrics` installs around dispatch; the handler runs outside the monitor) and
`SessionRegistry` (open/close/size under one monitor; `Outcome` CREATED, EXISTS or FULL; the
`X-Session-Key` routes). LoomServer v0.10 adds `/metrics`, `POST /session/open` and
`POST /session/close`.

What still breaks: nothing yet says how an object built by one thread becomes visible to another —
Chapter 11.

## The programs (`steps/`)

Compiled together against `source/`, as the chapter does.

| File | What it shows |
|---|---|
| `VisibilityLab.java` | deliberately insufficient: a plain flag the spinning worker may never see; then `volatile` |
| `InvariantLab.java` | deliberately insufficient: three `AtomicLong`s break `started = active + completed`; then `RequestMetrics` |
| `CheckThenActLab.java` | deliberately broken: size-then-add on a concurrent set, forced by a barrier; then `SessionRegistry` |
| `CasLab.java` | deliberately broken: `get()` then `incrementAndGet()` passes a limit; the CAS loop (Listing 10.6) does not |

```text
javac -d out source/*.java
javac -cp out -d out chapter10/steps/*.java
java -cp out VisibilityLab
java -cp out InvariantLab
java -cp out CheckThenActLab
java -cp out CasLab
```

VisibilityLab's plain half shows permitted, not required, behaviour: it stayed in its loop on the
recording machine with OpenJDK 21 and 25, and may stop on another JVM or with the JIT disabled. The
recording accepts either outcome. InvariantLab and CasLab are stress runs: the zero and the limit of
500 are guaranteed; the counts of the broken halves vary.

## Tests (`source/`)

The chapter has no test class of its own. `RequestMetrics` is exercised through every router built
with `Router.Builder.metrics`, and later by Chapter 17's `ConcurrencyTestingLab`.

## Recording

```text
bash scripts/record-chapter10.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). The server step runs `java -cp out LoomServer` once `ResourceRoutes` (Appendix G) is part of
`source/`. Until then `LoomServer.main` serves only the Chapter 4 routes, and the script starts
`scripts/harness/Part3Server.java` instead: the same Part III route handlers, built with the same
classes, served through `LoomServer.handle` with one virtual thread per connection. The transcript
of the server log says which one ran.

## Provenance

- `MaintenanceSignal.java` and `SynchronizedCounter.java` are Listings 10.1 and 10.2, complete; they
  are the classes in `source/` and in `src/`.
- `RequestMetrics.java` is 35 lines, of which lines 5–28 are Listings 10.3 and 10.4; the imports, the
  `Snapshot` record and `response()` (the `/metrics` text) were reconstructed for this edition.
- `SessionRegistry.java` is 43 lines, of which lines 12–23 are Listing 10.5; the constructor, key
  validation and `handle(request, opening)` were reconstructed for this edition.
- The four step programs were written for this edition; Listing 10.6 is lines 20–26 of `CasLab.java`.
  Author review required.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
