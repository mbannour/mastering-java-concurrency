# Chapter 10 — Thread Safety, Race Conditions and Shared State

Every listing, command and transcript that Chapter 10 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 168)

```text
javac -d out source/*.java
javac -cp out -d out chapter10/steps/*.java
java -cp out VisibilityLab
```

## VisibilityLab (book page 168)

```text
$ java -cp out VisibilityLab
plain field:  main wrote stop = true; three seconds later the worker is STILL SPINNING
volatile field: main wrote stop = true; the worker stopped within 1 ms
```

## Listing 10.1 MaintenanceSignal.java (lines 1–5 of 5) — one independent flag

Book page 170. Status: complete; verbatim in `source/` and `chapter10/src/`.

```java
final class MaintenanceSignal {
  private volatile boolean enabled;
  void set(boolean value) { enabled = value; }
  boolean enabled() { return enabled; }
}
```

## InvariantLab (book page 171)

```text
$ java -cp out InvariantLab
three AtomicLongs:  384692 of 1000000 snapshots broke started = active + completed
afterwards, at rest:  started=1364987 active=0 completed=1364987 (consistent: true)
one monitor (RequestMetrics): 0 of 1000000 snapshots broke it
```

## Listing 10.2 SynchronizedCounter.java (lines 1–5 of 5) — both the write and the read take the monitor

Book page 171. Status: complete; verbatim in `source/` and `chapter10/src/`.

```java
final class SynchronizedCounter {
  private long count;
  synchronized void increment() { count++; }
  synchronized long count() { return count; }
}
```

## Listing 10.3 RequestMetrics.java (lines 5–16 of 35) — one monitor guards the rule, not the fields

Book page 172. Status: excerpt; the same lines of `source/RequestMetrics.java`.

```java
private long started, active, completed, failed;
private final LongAdder observations = new LongAdder();
private synchronized void begin() { started++; active++; }
private synchronized void finish(boolean failure) {
  active--;
  completed++;
  if (failure) failed++;
}
synchronized Snapshot snapshot() {
  return new Snapshot(started, active, completed, failed);
}
long observations() { return observations.sum(); }
```

## Listing 10.4 RequestMetrics.java (lines 17–28 of 35) — the handler runs outside the monitor

Book page 172. Status: excerpt; the same lines of `source/RequestMetrics.java`.

```java
HttpResponse track(Router.Handler handler, HttpRequest request) {
  begin();
  boolean failure = true;
  try {
    observations.increment();
    HttpResponse response = handler.handle(request);
    failure = response.status() >= 500;
    return response;
  } finally {
    finish(failure);
  }
}
```

## CheckThenActLab (book page 173)

```text
$ java -cp out CheckThenActLab
concurrent set, capacity 1, check then add: size 2
SessionRegistry, capacity 1: size 1, outcomes [CREATED, FULL]
```

## Listing 10.5 SessionRegistry.java (lines 12–23 of 43) — check and act under one monitor

Book page 174. Status: excerpt; the same lines of `source/SessionRegistry.java`.

```java
synchronized Outcome open(String key) {
  validate(key);
  if (keys.contains(key)) return Outcome.EXISTS;
  if (keys.size() >= capacity) return Outcome.FULL;
  keys.add(key);
  return Outcome.CREATED;
}
synchronized boolean close(String key) {
  validate(key);
  return keys.remove(key);
}
synchronized int size() { return keys.size(); }
```

## CasLab (book page 174)

```text
$ java -cp out CasLab
get() then incrementAndGet(), 200 runs: highest count 503 (limit 500)
compareAndSet loop, 200 runs:  highest count 500 (limit 500)
```

## Listing 10.6 CasLab.java (lines 20–26 of 53) — decide on what was read; write only if it is still true

Book page 175. Status: excerpt; the same lines of `chapter10/steps/CasLab.java`.

```java
static boolean casLoop(AtomicInteger used) {
  for (;;) {
    int now = used.get();
    if (now >= LIMIT) return false;  // decide on what was read
    if (used.compareAndSet(now, now + 1)) return true; // write only if still true
  }
}
```

## Version 0.10 (book page 175)

```text
java -cp out LoomServer
```

## Transcript (book page 176)

```text
$ curl -s http://127.0.0.1:8080/health
UP
$ curl -s http://127.0.0.1:8080/nothing-here -o /dev/null -w '%{http_code}\n'
404
$ curl -s http://127.0.0.1:8080/metrics
started=3
active=1
completed=2
failed=0
observations=3
$ curl -s -X POST -H 'X-Session-Key: alice' http://127.0.0.1:8080/session/open
Created
$ curl -s -X POST -H 'X-Session-Key: alice' http://127.0.0.1:8080/session/open
Already registered
```
