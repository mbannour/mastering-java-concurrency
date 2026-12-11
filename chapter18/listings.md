# Chapter 18 — Observability, Diagnostics and Production Reliability

Every listing, command and transcript that Chapter 18 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`. In the server
transcripts the timestamps are replaced by `...` and durations vary.

## Compiling and running the chapter's programs (book page 258)

```text
javac -d out source/*.java
javac -cp out -d out chapter18/steps/*.java
java -cp out Step1Blind
```

## Step1Blind, after the traffic (book page 258)

```text
$ curl -s http://127.0.0.1:8080/health
UP
(the server printed nothing else)
```

## Listing 18.1 DispatchTelemetry.java (lines 37–57 of 64) — one wrapper, three signals

Book page 259. Status: excerpt; the same lines of `source/DispatchTelemetry.java`.

```java
HttpResponse track(Router.Handler handler, HttpRequest request) {
  long id=ids.incrementAndGet(), start=System.nanoTime();
  var event=new DispatchEvent(); event.requestId=id; event.status=500;
  event.begin();
  try {
    var response=handler.handle(request);
    event.status=response.status();
    return response;
  } finally {
    event.end();
    long nanos=System.nanoTime()-start;
    record(nanos,event.status);
    event.commit();
    try {
      sink.accept("{\"event\":\"dispatch\",\"time\":\""+Instant.now()+
          "\",\"request_id\":"+id+",\"status\":"+event.status+
          ",\"duration_ns\":"+nanos+"}");
    } catch (RuntimeException ignored) { /* isolate logging failure */ }
  }
}
HttpResponse report() {
```

## Step2Observable, the same traffic (book pages 259–260)

```text
java -cp out Step2Observable

$ # the server's own output:
{"event":"dispatch","time":"...","request_id":1,"status":200,"duration_ns":186959351}
{"event":"dispatch","time":"...","request_id":2,"status":200,"duration_ns":9737}
{"event":"dispatch","time":"...","request_id":3,"status":200,"duration_ns":7449}
{"event":"dispatch","time":"...","request_id":4,"status":200,"duration_ns":6567}
{"event":"dispatch","time":"...","request_id":5,"status":200,"duration_ns":5905}
{"event":"dispatch","time":"...","request_id":7,"status":500,"duration_ns":31062}
{"event":"dispatch","time":"...","request_id":6,"status":200,"duration_ns":1200322817}
{"event":"dispatch","time":"...","request_id":8,"status":200,"duration_ns":1200142969}
$ curl -s http://127.0.0.1:8080/telemetry
completed=8
failed=1
buckets=[5, 0, 0, 1, 0, 2]

$ curl -s http://127.0.0.1:8080/ready
READY
```

## HistogramLab (book pages 260–261)

```text
java -cp out HistogramLab

$ java -cp out HistogramLab
keeping every latency: 2000 requests/s for a day = 172,800,000 samples = 1,382 MB as a long[]
keeping six counters:  48 bytes, on any day

10 ms exactly, and 10 ms + 1 ns: [1, 1, 0, 0, 0, 0]
95 x 4 ms, 3 x 180 ms, 2 x 420 ms (failed): [95, 0, 0, 5, 0, 0] completed=100 failed=2
the 99th percentile is somewhere in the bucket 100-500 ms (the true value was 420 ms)
```

## Listing 18.2 DispatchTelemetry.java (lines 26–37 of 64) — six counters and a rule between them

Book page 262. Status: excerpt; the same lines of `source/DispatchTelemetry.java`.

```java
record Snapshot(long completed, long failed, long[] buckets) {
  Snapshot { buckets = buckets.clone(); }
  @Override public long[] buckets() { return buckets.clone(); }
}
synchronized Snapshot snapshot() { return new Snapshot(completed,failed,buckets); }
synchronized void record(long nanos, int status) {
  int i=0;
  while(i<LIMITS.length && nanos>LIMITS[i]*1_000_000L) i++;
  buckets[i]++; completed++;
  if(status>=500) failed++;
}
HttpResponse track(Router.Handler handler, HttpRequest request) {
```

## Listing 18.3 DispatchTelemetry.java (lines 8–14 of 64) — a custom event

Book page 263. Status: excerpt; the same lines of `source/DispatchTelemetry.java`.

```java
@Name("loomserver.Dispatch") @Label("HTTP dispatch")
@Category({"LoomServer", "HTTP"}) @Enabled(false)
static final class DispatchEvent extends Event {
  long requestId;
  int status;
}
private final AtomicLong ids = new AtomicLong();
```

## JfrLab (book page 263)

```text
java -cp out JfrLab

$ java -cp out JfrLab
recording written: dispatch.jfr, 109 KB
  loomserver.Dispatch  requestId=1  status=200  thread=main
  loomserver.Dispatch  requestId=2  status=404  thread=main
  loomserver.Dispatch  requestId=3  status=503  thread=main
  loomserver.Dispatch  requestId=4  status=500  thread=main
log lines written: 4; histogram completed=4 failed=2
```
