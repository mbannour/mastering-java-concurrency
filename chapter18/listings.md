# Chapter 18 — Observability, Diagnostics and Production Reliability

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Listing 18.1 DispatchTelemetry.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 221)

```text
import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.time.Instant;
import jdk.jfr.*;
/** Optional dispatch instrumentation; no user-supplied strings in logs. */
final class DispatchTelemetry {


  @Name("loomserver.Dispatch") @Label("HTTP dispatch")
  @Category({"LoomServer", "HTTP"}) @Enabled(false)
  static final class DispatchEvent extends Event {
    long requestId;
    int status;
  }
  private final AtomicLong ids = new AtomicLong();
  private final long[] buckets = new long[6];
  private static final long[] LIMITS = {10,50,100,500,1000};
  private final Consumer<String> sink;
  private long completed, failed;
  private volatile boolean ready;
  DispatchTelemetry(Consumer<String> sink) { this.sink = sink; }
  void ready(boolean value) { ready = value; }
  HttpResponse readiness() {
    return ready ? HttpResponse.text(200,"OK","READY") :
        HttpResponse.text(503,"Service Unavailable","NOT READY");
  }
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


        var s=snapshot();
        return HttpResponse.text(200,"OK","completed="+s.completed()+
            "\nfailed="+s.failed()+"\nbuckets="+java.util.Arrays.toString(s.buckets())+
            "\nheap_used="+ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed()+
            "\nplatform_threads="+ManagementFactory.getThreadMXBean().getThreadCount());
    }
}
```

## Block 2 (PDF page 223)

```text
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build ObservableServer 8080
# In another terminal:
curl http://localhost:8080/health
curl http://localhost:8080/ready
curl http://localhost:8080/telemetry
java -Dloom.logs=dispatch.jsonl -cp build ObservabilityLab dispatch.jfr
jfr print --events loomserver.Dispatch dispatch.jfr
```

## Block 3 (PDF page 223)

```text
PASS exact histogram boundaries and defensive snapshots
PASS real TCP readiness, exception accounting, correlation and JFR: [200, 200, 500, 503]
```
