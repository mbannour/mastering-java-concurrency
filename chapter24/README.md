# Chapter 24 — Scoped Values and Context Propagation

Part VI · Modern Java and Project Loom · **LoomServer v0.24**

The request's identity rode safely on a `ThreadLocal`, right up until the pool reused that thread for the
next request. Version 0.24 makes the context an immutable value passed on purpose to every child, and shows
`ScopedValue` separately on the release it belongs to.

## Sections

- 24.1 Step 1: Say it explicitly
- 24.2 Step 2: A binding with a visible lifetime
- 24.3 Step 3: Across threads, only along the tree
- 24.4 Step 4: Java 21 and Java 25
- 24.5 What version 0.24 is, and what it is not
- 24.6 Reproducing this chapter
- 24.7 Exercises
- 24.8 Recall
- 24.9 References

## What was built

Version 0.24, `ContextServer` (`source/ContextServer.java`, 47 lines): `record Context(String requestId)`
with `static Context create()` (a random UUID), `@FunctionalInterface interface Child { String
call(Context context) throws Exception; }`, and `static Router routes(Child profile, Child activity)`:
`/health`, and `/context` behind a `Semaphore(8)`, which creates one `Context` per request and hands the
same object to both children through `RequestScope.fetch` with a 750 ms budget (502, 504 and 503 as in
Chapter 23). `main`: `java -cp out ContextServer [port]`, children that echo `profile:<id>` and
`activity:<id>`, on `VirtualServer` with capacity 128.

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter24/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `LostContextLab` | Which request a child believes it belongs to: `ThreadLocal`, `InheritableThreadLocal` on a new thread and on a pooled worker, and the value passed as an argument (deterministic) | `java -cp out LostContextLab` |

The version-specific programs are in `source/preview/` (see its README):

```text
javac --enable-preview --release 21 -d out21 source/preview/java21/Context21.java              # JDK 21
java --enable-preview -cp out21 Context21
$JAVA25_HOME/bin/javac --release 25 -d out25 source/preview/java25/ScopedStable25.java
$JAVA25_HOME/bin/java -cp out25 ScopedStable25
```

## Test

`ContextTest` in `source/` (four PASS groups):

```text
PASS context binding is visible inside and cleared after
PASS nested bindings restore the enclosing value
PASS context is restored on exceptional unwinding
PASS context does not leak onto a reused pooled thread
```

It exercises Chapter 11's `RequestContext` (the server's stable, `ThreadLocal`-backed binding with
try/finally restoration) on platform and virtual threads; reproduces the raw `ThreadLocal` leak and the
stale `InheritableThreadLocal` on a reused single-thread pool as controls, and checks that
`RequestContext` leaves nothing behind there; and checks over TCP that `ContextServer`'s two children see
their own request's id and that two requests get different ids.

## Reproducing

```text
bash scripts/record-chapter24.sh
JAVA25_HOME=/path/to/jdk-25 bash scripts/record-chapter24.sh   # also records ScopedStable25
```

LostContextLab's four lines are checked exactly. The script checks that the three ids in each `/context`
response agree and counts distinct ids across the two requests itself. `Context21` is recorded when `java`
is JDK 21, `ScopedStable25` when `java` is JDK 25 or `JAVA25_HOME` is set.

## Provenance

- `source/ContextServer.java` was **reconstructed for this edition**: the book prints Listing 24.1
  (lines 6–13 of 47) and Listing 24.2 (lines 20–28 of 47), placed verbatim at those line numbers; the rest
  follows an earlier draft of the manuscript. Author review required. `src/ContextServer.java` is a copy
  of it for this chapter.
- `source/preview/java21/Context21.java` and `source/preview/java25/ScopedStable25.java` are the book's
  programs, verbatim (as Appendix D records, two lines of shell captured at the end of the supplied
  `ScopedStable25.java` were removed).
- `source/ContextTest.java` was written for this edition (Appendix D).
- Every program in `steps/` was written for this edition.
- `listings.md` lists every listing, command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
