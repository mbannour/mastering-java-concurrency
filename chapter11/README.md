# Chapter 11 — Sharing Objects, Immutability and Safe Publication

Part III · Correctness under Concurrency · **LoomServer v0.11**

A fully validated, immutable configuration object is published — and another thread reads it
half-constructed. The chapter publishes a whole edition through one reference, recognises
constructor escape and shallow immutability, and scopes `ThreadLocal` context so that pooled
threads do not carry one request's state into the next.

## Sections

11.1 Step 1: Publish a whole edition · 11.2 Step 2: When is an object safe to hand over? ·
11.3 Step 3: State that is not shared at all · 11.4 Step 4: Create it once, later · 11.5 The server ·
11.6 What version 0.11 is, and what it is not · 11.7 Reproducing this chapter · 11.8 Exercises ·
11.9 Recall · 11.10 References

## What you build

`LiveConfig` (an immutable, validated `Snapshot` record with a frozen feature set, published through
one `AtomicReference`; `reload` refuses a version that is not newer; `defaults()` describes as
`1:LoomServer:false:reports,search`), `RequestContext` (`within(snapshot, action)` restores or
removes on every way out; `current()`), `LazyService` (the holder idiom) and `Escaping` (the
deliberately broken constructor escape). LoomServer v0.11 adds the read-only `GET /config`;
reloading is an in-process call, and there is deliberately no HTTP endpoint that writes
configuration.

What still breaks: every request that needs the report still computes it — Chapter 12.

## The programs (`steps/`)

Compiled together against `source/`.

| File | What it shows |
|---|---|
| `MixedConfigLab.java` | deliberately insufficient: two volatile fields mix editions; one `LiveConfig` reference does not; a stale publisher is refused |
| `EscapeLab.java` | deliberately broken: a listener reads a final field before it is assigned; a record holding the caller's set; `Set.copyOf` |
| `ThreadLocalLab.java` | deliberately insufficient: a `ThreadLocal` leaks to the next task on a pooled worker and does not follow work to another thread |

```text
javac -d out source/*.java
javac -cp out -d out chapter11/steps/*.java
java -cp out MixedConfigLab
java -cp out EscapeLab
java -cp out ThreadLocalLab
```

EscapeLab and ThreadLocalLab are deterministic. In MixedConfigLab the zeros are guaranteed by the
design; the count of mixed readings varies.

## Tests (`source/`)

`PublicationTest`:

```text
PASS defensive copies and immutable snapshot
PASS coherent monotonic reload and old snapshot: platform
PASS coherent monotonic reload and old snapshot: virtual
PASS nested context restoration and pooled-worker cleanup
PASS real TCP live reload without restart
PASS holder lazy initialization identity
```

```text
javac --release 21 -Xlint:all -d build source/*.java
java -cp build PublicationTest
```

The real-TCP group replaces the configuration under a running `ManagedServer` whose router has the
`/config` route of Appendix G's `ResourceRoutes`.

## Recording

```text
bash scripts/record-chapter11.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). The server step runs `java -cp out LoomServer` once `ResourceRoutes` (Appendix G) is part of
`source/`. Until then `LoomServer.main` serves only the Chapter 4 routes, and the script starts
`scripts/harness/Part3Server.java` instead: the same Part III route handlers, built with the same
classes, served through `LoomServer.handle` with one virtual thread per connection. The transcript
of the server log says which one ran.

## Provenance

- `Escaping.java` and `LazyService.java` are Listings 11.2 and 11.4, complete; they are the classes in
  `source/` and in `src/`.
- `LiveConfig.java` is 34 lines, of which lines 5–30 are Listing 11.1; the imports and the body of
  `defaults()` (which the chapter's `/config` transcript fixes) were reconstructed for this edition.
- `RequestContext.java` is 18 lines, of which lines 7–17 are Listing 11.3; the `ThreadLocal` field and
  `current()` (used by Appendix G's `/config` route) were reconstructed for this edition.
- `PublicationTest` and the three step programs were written for this edition. Author review required.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
