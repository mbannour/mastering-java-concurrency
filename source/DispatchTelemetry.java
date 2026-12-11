import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.time.Instant;
import jdk.jfr.*;
// Dispatch instrumentation; no user-supplied strings in logs. Lines 8–14, 26–37 and 37–57 are Listings 18.3, 18.2 and 18.1; the rest was reconstructed for this edition from Chapter 18. Author review required.
final class DispatchTelemetry {
  @Name("loomserver.Dispatch") @Label("HTTP dispatch")
  @Category({"LoomServer", "HTTP"}) @Enabled(false)
  static final class DispatchEvent extends Event {
    long requestId;
    int status;
  }
  private final AtomicLong ids = new AtomicLong();
  private final long[] buckets = new long[6];
  private static final long[] LIMITS = {10, 50, 100, 500, 1000};
  private final Consumer<String> sink;
  private long completed, failed;
  private volatile boolean ready;
  DispatchTelemetry(Consumer<String> sink) { this.sink = java.util.Objects.requireNonNull(sink); }
  void ready(boolean value) { ready = value; }
  HttpResponse readiness() {
    return ready ? HttpResponse.text(200, "OK", "READY")
        : HttpResponse.text(503, "Service Unavailable", "NOT READY");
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
    return HttpResponse.text(200, "OK", "completed="+s.completed()+
        "\nfailed="+s.failed()+"\nbuckets="+java.util.Arrays.toString(s.buckets())+
        "\nheap_used="+ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed()+
        "\nplatform_threads="+ManagementFactory.getThreadMXBean().getThreadCount()+"\n");
  }
}
