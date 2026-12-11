# Chapter 25 — Building a Production-Oriented Virtual-Thread Web Container

Part VI · Modern Java and Project Loom · **LoomServer v0.25 / v1.0**

Twenty-five chapters of mechanisms, assembled into one container with real ownership, admission,
middleware and a shutdown you can observe: connector, protocol, routing, filters, structured fan-out,
explicit context, and a drain that waits before it insists.

## Sections

- 25.1 Step 1: The code around every handler
- 25.2 Step 2: One context per request
- 25.3 Step 3: Stopping without dropping
- 25.4 Step 4: The whole thing
- 25.5 What version 1.0 is, and what it is not
- 25.6 Reproducing this chapter
- 25.7 Exercises
- 25.8 Recall
- 25.9 References

## What was built

`StepContainer` (`source/StepContainer.java`, 183 lines), standing in for the manuscript's WebContainer:

- the application model: `interface Endpoint { HttpResponse handle(HttpRequest r, Context c); }`,
  `interface Filter { HttpResponse handle(HttpRequest r, Context c, Endpoint next); }`,
  `interface Child { String call(Context c) throws Exception; }`,
  `record Context(String id, LiveConfig.Snapshot config, Deadline deadline)` and
  `static Endpoint pipeline(Endpoint terminal, List<Filter> filters)` (built inside out from a frozen copy);
- `StepContainer(int port, int capacity, Child profile, Child activity, Consumer<String> log)`: a loopback
  connector with a connection limit, a ten-second deadline per connection and one virtual thread
  (`loom-container-N`) per admitted connection running `LoomServer.handle`; a `Router` with
  `RequestMetrics`; `application()` creating one `Context` per request (UUID, one `config.snapshot()`, the
  connection's deadline) inside `DispatchTelemetry.track`; a maintenance filter (503 "Maintenance" when the
  request's snapshot says so) in front of `/overview`, which is Chapter 23's `RequestScope.fetch` behind
  `Semaphore(8)` (503/502/504/503 as before);
- routes `/health` and `/overview` (application dispatches, recorded by telemetry), `/ready`
  (`telemetry.readiness()`), `/metrics` (`RequestMetrics.response()`), and 404 for anything else;
- lifecycle: `void run()` (marks ready), `void beginDrain()` (not ready, listener closed, executor
  `shutdown()`), `boolean shutdownGracefully(long graceMs, long forceMs)`, `void close()` (forced: sockets
  closed, `shutdownNow()`), `boolean awaitTermination(long, TimeUnit)`, plus `int port()`,
  `boolean stopping()`, `int rejected()`, `int activeConnections()`, and the fields `config` (a
  `LiveConfig`) and `telemetry`;
- `main`: `java -cp out StepContainer [port] [capacity]` (defaults 8080 and 128; children that echo
  `profile:<id>` and `activity:<id>`; the dispatch log goes to standard output).

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter25/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `FilterLab` | Filters A and B around an endpoint: in, in, work, out, out; and B refusing without calling `next` (deterministic) | `java -cp out FilterLab` |
| `ContainerLab` | `VirtualServer.close()` drops a request; the container's drain refuses new connections and answers the admitted one; a reload to maintenance refuses `/overview` only; telemetry counts | `java -cp out ContainerLab` |
| `KeepAliveDrainLab` | Deliberately shows a limit of the drain: an idle keep-alive connection holds it for the whole grace interval, until the forced phase | `java -cp out KeepAliveDrainLab` |

## Test

There is no test class for this chapter. The manuscript's ContainerTest was not supplied, and its three
reported results were not reproduced (Appendix D). The record script below checks the chapter's
observations.

## Reproducing

```text
bash scripts/record-chapter25.sh
```

FilterLab is deterministic and checked line for line, in order. ContainerLab's lines are checked exactly
apart from its one time figure (0.5 to 0.9 s, including the first request's cold start). The script then
starts `StepContainer` and checks `/health`, `/overview` (the same id three times), `/ready`, a 404 and
`/metrics`.

## Provenance

- `source/StepContainer.java` was **written for this edition** around the four WebContainer excerpts the
  manuscript prints (Listings 25.1 to 25.4), placed verbatim at the line numbers their captions give (lines
  29–50, 82–89, 89–108 and 142–160 of 183); everything else reuses the book's existing components
  (VirtualServer's connector, `LoomServer.handle`, `Router` with `RequestMetrics`, `DispatchTelemetry`,
  `LiveConfig`, `RequestScope`). It awaits the author's review. `src/StepContainer.java` is a copy of it
  for this chapter.
- Every program in `steps/` was written for this edition. `KeepAliveDrainLab` is not in the book; it
  demonstrates the limitation that section 25.3 states in prose.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
