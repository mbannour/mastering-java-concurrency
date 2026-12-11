# Chapter 8 — Admission Control, Backpressure and Resource Isolation: listings

Every listing, command and transcript printed in Chapter 8 of this edition, in book order, cleaned of
PDF artifacts. Callout markers are removed from the code and given as numbered notes below each listing.
Transcripts are the book's recordings; `scripts/record-chapter08.sh` produces this machine's versions in
`steps/transcripts/` (its request transcripts are piped through `sort`, as section 8.7 describes).

## One slow route takes every worker (book page 142)

```text
javac -d out source/*.java
javac -cp out -d out chapter08/steps/*.java
java -cp out Step1Starved

$ for i in 1 2 3; do curl -s -o /dev/null -w 'report: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/report & done
$ sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/health; wait
health: 200 after 1.3 s
report: 200 after 1.5 s
report: 200 after 1.5 s
report: 200 after 1.5 s
```

## Step 1: SemaphoreLab (book page 143)

```text
java -cp out SemaphoreLab

$ java -cp out SemaphoreLab
release on the next line: 0 of 10 permits left after 200 calls, 100 calls refused
release in finally:       10 of 10 permits left after 200 calls, 0 calls refused
release() with nothing acquired: 3 permits in a semaphore created with 2
```

## Listing 8.1 Bulkhead.java — lines 5–28 of 28: a permit held for exactly the protected call (book page 144)

The book prints the whole class except its imports. [`source/Bulkhead.java`](../source/Bulkhead.java) and
[`src/Bulkhead.java`](src/Bulkhead.java) are this listing verbatim, with lines 1–4 (three imports and a
one-line class comment) added.

```java
final class Bulkhead {
  private final Semaphore permits;
  private final AtomicLong rejected = new AtomicLong();
  Bulkhead(int capacity) {
    if (capacity <= 0) throw new IllegalArgumentException();
    permits = new Semaphore(capacity);
  }
  Router.Handler protect(Router.Handler delegate) {
    Objects.requireNonNull(delegate);
    return request -> {
      if (!permits.tryAcquire()) {
        rejected.incrementAndGet();
        return HttpResponse.text(503, "Service Unavailable", "Resource busy");
      }
      try {
        return delegate.handle(request);
      } finally {
        permits.release();
      }
    };
  }
  int available() { return permits.availablePermits(); }
  long rejected() { return rejected.get(); }
}
```

1. A decorator: the policy wraps a handler. Each route can have its own bulkhead, and the handler knows nothing about it.
2. Fail fast. No permit, no waiting: a saturated dependency produces 503 replies, not a crowd of blocked workers.
3. The permit is held for the real duration of the protected work, no longer and no shorter.
4. Released once, in `finally`, reached only on the path that acquired.

## Step 2: Step2Bulkhead (book pages 144–145)

```text
java -cp out Step2Bulkhead

$ for i in 1 2 3; do curl -s -o /dev/null -w 'report: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/report & done
$ sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/health; wait
health: 200 after 0.0 s
report: 200 after 1.5 s
report: 200 after 1.5 s
report: 503 after 0.0 s
```

## Step 3: BucketLab (book page 146)

```text
java -cp out BucketLab

$ java -cp out BucketLab
at 0 ms, five requests:      pass pass pass refuse refuse
250 ms later, one request:   refuse
500 ms later, two requests:  pass refuse
a minute later, five requests: pass pass pass refuse refuse
```

## Listing 8.2 TokenBucket.java — excerpt, lines 18–28 of 34: refill on demand, then take (book page 147)

The complete class is [`source/TokenBucket.java`](../source/TokenBucket.java), reconstructed for this edition
around this excerpt.

```java
synchronized boolean tryTake() {
  long now = clock.getAsLong();
  long elapsed = now - last;
  if (elapsed > 0) {
    tokens = Math.min(capacity, tokens + elapsed * perNano);
    last = now;
  }
  if (tokens < 1) return false;
  tokens -= 1;
  return true;
}
```

1. One lock for two fields: refill-then-take reads and writes both `tokens` and `last`. The lock makes the pair one step.
2. Tokens are computed when someone asks. Fractions accumulate; the cap is what limits a burst after a quiet spell.
3. No token, no waiting.

```text
$ for i in 1 2 3 4 5; do curl -s -o /dev/null -w '%{http_code} ' http://127.0.0.1:8080/limited; done
200 200 200 429 429
```
