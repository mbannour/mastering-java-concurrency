# Chapter 12 — Concurrent Collections, Caching and Single-Flight Computation

Part III · Correctness under Concurrency · **LoomServer v0.12**

A hundred requests miss the cache for the same key in the same millisecond. The chapter reads the
contracts of the concurrent collections precisely, shows why get-load-put and `computeIfAbsent` are
the wrong shapes for a slow load, and builds a bounded single-flight cache: one loader per key,
followers waiting on their own deadlines, and no stale value resurrected after invalidation.

## Sections

12.1 Step 1: What does a concurrent collection guarantee? · 12.2 Step 2: Why not computeIfAbsent? ·
12.3 Step 3: One load per key, with the lock released · 12.4 Step 4: The cases a cache gets wrong ·
12.5 The server · 12.6 What version 0.12 is, and what it is not · 12.7 Reproducing this chapter ·
12.8 Exercises · 12.9 Recall · 12.10 References

## What you build

`ReportCache<K,V>` (entries and flights in two plain maps under one monitor, never held during the
load; bounded entries with lazy TTL expiry and FIFO eviction; bounded flights; followers wait on a
private `CompletableFuture` within their own `Deadline`; invalidation marks a running flight so its
result is returned but not stored; a failed load reaches every waiter and is not cached;
`Stats(entries, flights, hits, joins, loads, evictions)`) and `CacheRoutes` (the report cached under
the configuration's version, so a new `LiveConfig` edition makes old reports unreachable). LoomServer
v0.12 adds `/cached-report` and `/cache-stats`.

What still breaks: `synchronized` cannot time out, cannot be interrupted while waiting and has one
wait set — Chapter 13.

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `StampedeLab.java` | deliberately broken: get, load, put produces the report fifty times for fifty clients; `computeIfAbsent` and `ReportCache` once |
| `BlockedBinLab.java` | OpenJDK behaviour, not an API promise: a put of another key in the same bin waits for a slow `computeIfAbsent` function |
| `FlightLab.java` | the TTL boundary, FIFO eviction, invalidation during a load and a failed load, with a test clock and latches |

```text
javac -d out source/*.java
javac -cp out -d out chapter12/steps/*.java
java -cp out StampedeLab
java -cp out BlockedBinLab
java -cp out FlightLab
```

FlightLab is deterministic. StampedeLab's 50 and 1 depend on all fifty clients checking within the
first load's 100 ms, which a barrier arranges; its millisecond figures vary.

## Tests (`source/`)

`CacheTest`:

```text
PASS single flight, overload and follower timeout: platform
PASS single flight, overload and follower timeout: virtual
PASS exact TTL boundary and bounded FIFO eviction
PASS invalidation prevents stale publication and overlapping reload
PASS failed load reaches followers and permits retry
PASS map atomic operations, snapshot iterator and queue bounds
PASS real TCP cache hit and configuration-version separation
```

```text
javac --release 21 -Xlint:all -d build source/*.java
java -cp build CacheTest
```

`CacheTest.request(int port, String path)` (and an overload taking a `ManagedServer`) sends one
`GET` over a new loopback connection and returns the whole response; `LockTest`, `PublicationTest`
and Chapter 17's `ConcurrencyTestingLab` use it.

## Recording

```text
bash scripts/record-chapter12.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). The server step runs `java -cp out LoomServer` once `ResourceRoutes` (Appendix G) is part of
`source/`. Until then `LoomServer.main` serves only the Chapter 4 routes, and the script starts
`scripts/harness/Part3Server.java` instead: the same Part III route handlers, built with the same
classes, served through `LoomServer.handle` with one virtual thread per connection. The transcript
of the server log says which one ran.

## Provenance

- `ReportCache.java` is 83 lines, of which lines 30–75 are Listings 12.1 and 12.2; the fields,
  records, constructor, the start of `get`, `invalidate` and `stats` were reconstructed for this
  edition from the behaviour Steps 3 and 4 describe.
- `CacheRoutes.java` (16 entries, 2 flights, a five-second TTL, a 100 ms report) and `CacheTest` were
  reconstructed for this edition from the chapter. The three step programs were written for this
  edition. Author review required.
- The chapter prints no complete class, so `src/` is empty.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
