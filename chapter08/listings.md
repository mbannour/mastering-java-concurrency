# Chapter 8 — Admission Control, Backpressure and Resource Isolation

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   if (!dbPermits.tryAcquire()) return reject(503);
   Response r = database.query(request);   // may throw
   dbPermits.release();
   return r;
```

## Block 2 (PDF page 106)

```text
if (!permits.tryAcquire()) {
  return overloaded();
}
try {
  return useResource();
} finally {
  permits.release();
}
```

## Listing 8.1 Bulkhead.java — compiled on JDK 21; exercised by AdmissionTest and 1 more (PDF page 106)

```text
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;
/** Fail-fast, per-resource admission. No waiting queue. */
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

## Listing 8.2 TokenBucket.java — compiled on JDK 21; exercised by AdmissionTest (PDF page 108)

```text
 import java.util.function.LongSupplier;
 /** Local token bucket; fractional refill; one token per admitted operation. */
 final class TokenBucket {
   private final int capacity;
   private final double perNano;
   private final LongSupplier clock;
   private double tokens;
   private long last;
   TokenBucket(int capacity, double perSecond, LongSupplier clock) {
     if (capacity <= 0 || !Double.isFinite(perSecond) || perSecond <= 0)


          throw new IllegalArgumentException();
      this.capacity = capacity;
      this.perNano = perSecond / 1_000_000_000.0;
      this.clock = java.util.Objects.requireNonNull(clock);
      tokens = capacity;
      last = clock.getAsLong();
    }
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
    Router.Handler protect(Router.Handler delegate) {
      java.util.Objects.requireNonNull(delegate);
      return request -> tryTake() ? delegate.handle(request)
          : HttpResponse.text(429, "Too Many Requests", "Rate limit reached");
    }
}
```

## Listing 8.3 ResourceRoutes.java — snapshot for this chapter; superseded in Chapter 11 (PDF page 109)

```text
final class ResourceRoutes {
  private ResourceRoutes() {}
  static Router create() {
    var reports = new Bulkhead(2);
    var search = new Bulkhead(3);
    var rate = new TokenBucket(5, 2, System::nanoTime);
    return new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200,"OK","Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
        .add("POST", "/echo", r -> new HttpResponse(200,"OK",r.body(),
        "application/octet-stream",""))
        .add("GET", "/report", reports.protect(r -> demo("Report")))
        .add("GET", "/search", search.protect(r -> demo("Search")))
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

## Block 6 (PDF page 111)

```text
PASS real TCP bulkhead rejection, isolated routes and recovery
PASS permit recovery after handler exception
PASS bounded permits and 100 rejections: platform
PASS bounded permits and 100 rejections: virtual
PASS deterministic token refill, burst cap and 429 mapping
PASS concurrent token accounting: 10 of 100 admitted
```

## Listing 8.4 AdmissionTest.java — compiled and run on JDK 21: all groups pass (PDF page 111)

```text
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
public class AdmissionTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  static HttpRequest request() { return new HttpRequest("GET", "/", Map.of(), new byte[0], false); }
  static HttpResponse ok() { return HttpResponse.text(200,"OK","done"); }
  static void await(CountDownLatch l) {
    try { check(l.await(5,TimeUnit.SECONDS), "gate timeout"); }
    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new
          IllegalStateException(e); }
  }
  static void isolation() throws Exception {
    var report = new Bulkhead(1); var search = new Bulkhead(1);
    var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
    var router = new Router.Builder()
       .add("GET","/report",report.protect(r -> {entered.countDown(); await(release); return
          ok();}))


         .add("GET","/search",search.protect(r -> ok()))
         .add("GET","/health",r -> ok()).build();
    try(var server = new DeadlineServer(0,router,3,4,3000,10000)) {
       var loop = CancellationTest.start(server);
       try(var a = ServerTest.connect(server.port())) {
         ConcurrentTest.send(a,"/report"); await(entered);
         try(var b = ServerTest.connect(server.port())) {
           ConcurrentTest.send(b,"/report"); check(PoolTest.response(b).contains("503 Service Unavailable"),"reject");
         }
         try(var b = ServerTest.connect(server.port())) {
           ConcurrentTest.send(b,"/search"); check(PoolTest.response(b).contains("200 OK"),"isolated search");
         }
         try(var b = ServerTest.connect(server.port())) {
           ConcurrentTest.send(b,"/health"); check(PoolTest.response(b).contains("200 OK"),"health");
         }
         release.countDown(); check(PoolTest.response(a).contains("200 OK"),"report finishes");
         try(var b = ServerTest.connect(server.port())) {
           ConcurrentTest.send(b,"/report"); check(PoolTest.response(b).contains("200 OK"),"recovery");
         }
         check(report.available()==1 && report.rejected()==1,"permit accounting");
       } finally { release.countDown(); server.beginDrain(); }
       loop.get(5,TimeUnit.SECONDS);
       check(server.awaitTermination(5,TimeUnit.SECONDS),"termination");
    }
    System.out.println("PASS real TCP bulkhead rejection, isolated routes and recovery");
  }
  public static void main(String[] args) throws Exception {
    isolation();
    var gate = new Bulkhead(1);
    var bad = gate.protect(r -> {throw new IllegalStateException("test");});
    try { bad.handle(request()); throw new AssertionError(); } catch(IllegalStateException
        expected) {}
    check(gate.available()==1 && gate.protect(r -> ok()).handle(request()).status()==200,"exception recovery");
    System.out.println("PASS permit recovery after handler exception");
    for(boolean virtual : new boolean[]{false,true}) {
      var g = new Bulkhead(2); var entered = new CountDownLatch(2); var release = new
          CountDownLatch(1);
      var guarded = g.protect(r -> {entered.countDown(); await(release); return ok();});
      try(var pool = virtual ? Executors.newVirtualThreadPerTaskExecutor() :
          Executors.newFixedThreadPool(2)) {
        try {
          var a = pool.submit(() -> guarded.handle(request())); var b = pool.submit(() ->
              guarded.handle(request()));
          await(entered); check(g.available()==0,"both occupied");


             for(int i=0;i<100;i++) check(guarded.handle(request()).status()==503,"over-admission");
             release.countDown(); check(a.get(5,TimeUnit.SECONDS).status()==200 &&
                 b.get(5,TimeUnit.SECONDS).status()==200,"success");
             check(g.available()==2 && g.rejected()==100,"accounting");
           } finally {release.countDown();}
         }
         System.out.println("PASS bounded permits and 100 rejections: " +
             (virtual?"virtual":"platform"));
       }
       var now = new AtomicLong(); var bucket = new TokenBucket(3,2,now::get);
       for(int i=0;i<3;i++) check(bucket.tryTake(),"initial burst");
       check(!bucket.tryTake(),"empty"); now.addAndGet(250_000_000);
       check(!bucket.tryTake(),"fraction");
       now.addAndGet(250_000_000); check(bucket.tryTake() && !bucket.tryTake(),"refill");
       now.addAndGet(10_000_000_000L); for(int i=0;i<3;i++) check(bucket.tryTake(),"capped burst");
       check(!bucket.tryTake(),"cap");
       var h = bucket.protect(r -> ok()); check(h.handle(request()).status()==429,"rate status");
       System.out.println("PASS deterministic token refill, burst cap and 429 mapping");
       var concurrent = new TokenBucket(10,1,()->0L);
       try(var p = Executors.newVirtualThreadPerTaskExecutor()) {
          var futures = new java.util.ArrayList<Future<Boolean>>();
          for(int i=0;i<100;i++) futures.add(p.submit(concurrent::tryTake));
          int accepted=0; for(var f:futures) if(f.get()) accepted++;
          check(accepted==10,"atomic token accounting");
       }
       System.out.println("PASS concurrent token accounting: 10 of 100 admitted");
   }
```
