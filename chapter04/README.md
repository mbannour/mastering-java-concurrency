# Chapter 4 — Routing, Resource Ownership and Server Lifecycle

Part I · From TCP to HTTP · **LoomServer v0.4**

A handler should never touch the socket, and a socket should never outlive its owner. The
routes leave the protocol code for a table that is frozen before it is published, the protocol
loop gains a boundary around application code, and `ManagedServer` gives the listener and the
connection being served one owner, guarded by the book's first lock.

## Sections

4.1 Step 1: Why is a new route a change to the server? · 4.2 Break it: one handler with a bug ·
4.3 Break it again: who else can change the table? ·
4.4 Step 2: A table that cannot change, and a server that survives its handlers ·
4.5 How do you stop a server? · 4.6 Step 3: What must the two threads agree on? ·
4.7 Break it: closing is not cancelling · 4.8 Version 0.4 · 4.9 What version 0.4 is, and what it is not ·
4.10 Part I in review · 4.11 Reproducing this chapter · 4.12 Exercises · 4.13 Recall · 4.14 References

## What you build

`Router` (a builder that copies both levels of the table on `build()`; 404, 405 with a computed
`Allow`, HEAD served by the GET handler), `ManagedServer` (single-use: `run()` once, an
idempotent `close()` safe from any thread that closes the listener and the active socket), and
LoomServer v0.4, whose `main` owns the server.

What still breaks: it is still one client at a time; a silent client still delays `/health` by
two seconds — Part II.

## The programs (`steps/`)

| File | What it shows |
|---|---|
| `Step1Table.java` | routes as data; deliberately broken: a throwing handler ends the JVM |
| `FreezeLab.java` | same map, outer copy, `Router.build()` (no network) |
| `Step2Boundary.java` | the protocol loop takes a `Router` and answers a failing handler with 500 |
| `Step3NaiveClose.java` | deliberately broken: closing the listener does not close the connection |
| `LifecycleLab.java` | what `ManagedServer.close()` does and does not stop |
| `LoomServer.java` | v0.4 |
| `Router.java` | this chapter's `Router` (no metrics yet) |
| `ManagedServer.java`, `FrameReader.java`, `HttpResponse.java` | identical to `source/` |
| `HttpRequest.java`, `HttpParser.java` | Chapter 3's versions |

```text
javac -d out chapter04/steps/*.java
java -cp out LifecycleLab
java -cp out LoomServer
```

## Tests (`source/`)

`ServerTest` — the v0.4 protocol regression (and the TCP helpers later tests use):

```text
PASS v0.4 routing, 404, 405 with Allow, Host, transfer-coding, length and header limits
PASS v0.4 HEAD, fixed-length echo and pipelined keep-alive pair
PASS v0.4 incomplete header times out with 408 and the server recovers
PASS v0.4 listener closure ends the run loop
```

`LifecycleTest`:

```text
PASS route snapshot, HEAD fallback, Allow and duplicate registration
PASS handler failure isolation and idempotent close
PASS active socket closure; running handler requires cooperation
```

```text
javac --release 21 -Xlint:all -d build source/*.java
java -cp build ServerTest
java -cp build LifecycleTest
```

## Recording

```text
bash scripts/record-chapter04.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). The two lifecycle programs pause
200 ms to let the server thread block before closing it, as the chapter says.

## Provenance

- `ManagedServer.java` is Listings 4.6 and 4.7 (the whole class apart from its imports); it is
  the class in `source/` and in `src/`.
- `Router.java` here is Listing 4.3 plus the dispatch of Step 1 and `defaults()`, as the chapter
  describes; `source/Router.java` is the final version of Appendix G, with `Builder.metrics()`.
- `LoomServer.java` here is v0.4 (Listing 4.8); `source/LoomServer.java` is the final version of
  Appendix G.
- `LifecycleTest` was reconstructed for this edition from the behaviour Chapter 4 describes;
  `ServerTest` is Appendix G's reconstruction. The step programs and laboratories were written for
  this edition; the printed line ranges match these files. Author review required.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
