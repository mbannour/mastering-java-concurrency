# Chapter 10 — Thread Safety, Race Conditions and Shared State

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   if (!sessions.containsKey(id)) {
       sessions.put(id, new Session(id));
   }
```

## Block 2 (PDF page 132)

```text
  PREDICT

  What changes if each worker calls incrementAndGet instead? Both increments are preserved and the
  final value is 102.
```

## Listing 10.1 SynchronizedCounter.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 132)

```text
  final class SynchronizedCounter {
    private long count;
    synchronized void increment() { count++; }
    synchronized long count() { return count; }
  }
```

## Listing 10.2 MaintenanceSignal.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 132)

```text
  final class MaintenanceSignal {
    private volatile boolean enabled;
    void set(boolean value) { enabled = value; }
    boolean enabled() { return enabled; }
  }
```

## Block 5 (PDF page 133)

```text
var count = new java.util.concurrent.atomic.AtomicLong();
count.incrementAndGet();
```

## Block 6 (PDF page 133)

```text
boolean reserve(AtomicLong used, long limit) {
  for (;;) {
    long n = used.get();
    if (n >= limit) return false;
    if (used.compareAndSet(n, n + 1)) return true;
  }
}
```

## Listing 10.3 RequestMetrics.java — compiled on JDK 21; exercised by PublicationTest and 2 more (PDF page 134)

```text
  import java.util.concurrent.atomic.LongAdder;
  /** Dispatch accounting, not transport delivery accounting. */
  final class RequestMetrics {
    record Snapshot(long started, long active, long completed, long failed) {}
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
    HttpResponse response() {
      Snapshot s = snapshot();
      return HttpResponse.text(200, "OK", "started=" + s.started()
          + "\nactive=" + s.active() + "\ncompleted=" + s.completed()
          + "\nfailed=" + s.failed() + "\nobservations=" + observations() + "\n");
    }
}
```

## Listing 10.4 SessionRegistry.java — compiled on JDK 21; exercised by PublicationTest and 1 more (PDF page 136)

```text
  import java.util.HashSet;
  import java.util.Set;
  /** Bounded educational registry. Keys are not authentication credentials. */
  final class SessionRegistry {
    enum Outcome { CREATED, EXISTS, FULL }
    private final int capacity;
    private final Set<String> keys = new HashSet<>();
    SessionRegistry(int capacity) {
      if (capacity <= 0) throw new IllegalArgumentException();
      this.capacity = capacity;
    }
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
    static void validate(String key) {
      if (key == null || !key.matches("[A-Za-z0-9_-]{1,64}"))
           throw new IllegalArgumentException("Invalid session key");
    }
    HttpResponse handle(HttpRequest request, boolean opening) {
      String key = request.headers().get("x-session-key");
      try {
        if (!opening) return close(key)
             ? HttpResponse.text(200, "OK", "Closed")
             : HttpResponse.text(404, "Not Found", "Unknown key");
        return switch (open(key)) {
           case CREATED -> HttpResponse.text(201, "Created", "Created");
           case EXISTS -> HttpResponse.text(200, "OK", "Already registered");
           case FULL -> HttpResponse.text(503, "Service Unavailable", "Registry full");
        };
      } catch (IllegalArgumentException e) {
        return HttpResponse.text(400, "Bad Request", "Invalid session key");
      }
    }
  }
```

## Listing 10.5 ResourceRoutes.java — snapshot for this chapter; superseded in Chapter 11 (PDF page 137)

```text
final class ResourceRoutes {
  private ResourceRoutes() {}
  static Router create(Dashboard dashboard) {
    return create(dashboard, new RequestMetrics(), new SessionRegistry(64));
  }
  static Router create(Dashboard dashboard, RequestMetrics metrics, SessionRegistry sessions) {
    var reports = new Bulkhead(2);
    var search = new Bulkhead(3);
    var rate = new TokenBucket(5, 2, System::nanoTime);
    return new Router.Builder().metrics(metrics)
        .add("GET", "/metrics", r -> metrics.response())
        .add("POST", "/session/open", r -> sessions.handle(r, true))
        .add("POST", "/session/close", r -> sessions.handle(r, false))
        .add("GET", "/hello", r -> HttpResponse.text(200,"OK","Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
        .add("POST", "/echo", r -> new HttpResponse(200,"OK",r.body(),
        "application/octet-stream",""))
        .add("GET", "/report", reports.protect(r -> demo("Report")))
        .add("GET", "/search", search.protect(r -> demo("Search")))
        .add("GET", "/dashboard", dashboard::handle)
        .add("GET", "/limited", rate.protect(r -> HttpResponse.text(200,"OK","Allowed")))
        .build();
  }
  private static HttpResponse demo(String name) {
    try { Thread.sleep(250); }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503,"Service Unavailable","Interrupted");
    }
    return HttpResponse.text(200,"OK",name);
  }
}
```

## Block 10 (PDF page 138)

```text
PASS forced lost update and atomic correction: platform
PASS 80000 AtomicLong and LongAdder increments: platform
PASS forced check-then-act failure and bounded registry: platform
PASS coherent metrics snapshots and exceptional cleanup: platform
PASS forced lost update and atomic correction: virtual
PASS 80000 AtomicLong and LongAdder increments: virtual
PASS forced check-then-act failure and bounded registry: virtual
PASS coherent metrics snapshots and exceptional cleanup: virtual
PASS volatile signal publishes preceding payload write
PASS real TCP session capacity, duplicate, validation, recovery and metrics
```

## Block 11 (PDF page 138)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build LoomServer 8080 4 16
```

## Block 12 (PDF page 138)

```text
curl -i -X POST -H 'X-Session-Key: demo' http://localhost:8080/session/open
curl -i http://localhost:8080/metrics
curl -i -X POST -H 'X-Session-Key: demo' http://localhost:8080/session/close
```
