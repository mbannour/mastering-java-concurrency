# Chapter 9 — Execution Policies and Asynchronous Task Composition

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 118)

```text
var a = new CompletableFuture<Integer>();
var b = new CompletableFuture<Integer>();
var mapped = a.thenApply(x -> x + 1);
var flat = a.thenCompose(x ->
    CompletableFuture.completedFuture(x * 2));
var combined = a.thenCombine(b, Integer::sum);
a.complete(3);
b.complete(5);
// mapped = 4, flat = 6, combined = 8




             stage T                        thenApply(T -> U)                               stage U


                                             thenCompose(T ->
             stage T                                                                  stage U, flattened
                                                   stage U)


                                            thenCombine(other,
          stages T and V                                                              stage R, after both
                                                      fn)
```

## Block 2 (PDF page 119)

```text
   new IllegalStateException("dependency failed"))
   .exceptionally(e -> 7);
```

## Block 3 (PDF page 120)

```text
                                                   timeout                                  operation exits

        Caller          waits in get(timeout)                          has moved on: 503 sent

    Operation                               remote call keeps running

        Permit                            held by the running operation                                 free



                                                                                                          time →
```

## Listing 9.1 AsyncWork.java — compiled on JDK 21; exercised by AsyncTest (PDF page 120)

```text
import java.util.concurrent.*;
import java.util.Objects;
/** A bounded executor with a resource permit acquired only by running work. */
final class AsyncWork implements AutoCloseable {
  private final ThreadPoolExecutor pool;
  private final Semaphore permits;
  AsyncWork(String name, int workers, int queue, int capacity) {
```

## Block 5 (PDF page 121)

```text
  new ArrayBlockingQueue<>(queue), Thread.ofPlatform().name(name,0)
  .inheritInheritableThreadLocals(false).factory(),
  new ThreadPoolExecutor.AbortPolicy());
```

## Block 6 (PDF page 121)

```text
 if (result.isDone()) return;
 if (deadline.remaining()==0) {
   result.completeExceptionally(new TimeoutException()); return;
 }
 if (!permits.tryAcquire()) {
   result.completeExceptionally(new RejectedExecutionException("resource busy")); return;
 }
 T value = null; Throwable failure = null;
 try {
   if (result.isDone()) return;
   if (deadline.remaining()==0) throw new TimeoutException();
   value=operation.call();
 } catch (InterruptedException e) {
   Thread.currentThread().interrupt(); failure=e;
 } catch (Throwable e) { failure=e; }
 finally { permits.release(); }
 // Publish only after actual resource cleanup.
 if (failure==null) result.complete(value);
 else {
   result.completeExceptionally(failure);
   if (failure instanceof Error e) throw e;
 }
```

## Block 7 (PDF page 121)

```text
    ↪   closed")); }
```

## Block 8 (PDF page 122)

```text
    }
    boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
      return pool.awaitTermination(time,unit);
    }
}
```

## Listing 9.2 Dashboard.java — compiled on JDK 21; exercised by AsyncTest and 3 more (PDF page 122)

```text
import java.util.concurrent.*;
/** Two independent simulated dependencies, each with its own bounded executor. */
final class Dashboard implements AutoCloseable {
  private final AsyncWork profiles = new AsyncWork("loom-profile-",2,4,2);
  private final AsyncWork activities = new AsyncWork("loom-activity-",2,4,2);
  private final Callable<String> profile, activity;
  Dashboard() { this(() -> simulated("profile",100), () -> simulated("activity",150)); }
  Dashboard(Callable<String> p, Callable<String> a) { profile=p; activity=a; }
  private static String simulated(String s, long ms) throws InterruptedException {
    Thread.sleep(ms); return s;
  }


    CompletableFuture<String> aggregate(Deadline deadline) {
      var p = profiles.submit(deadline, profile);
      var a = activities.submit(deadline, activity);
      return p.thenCombine(a, (x,y) -> x + " / " + y);
    }
    HttpResponse handle(HttpRequest request) {
      // Use the connection budget if supplied; cap this endpoint at 750 ms.
      long start = System.nanoTime();
      Deadline parent = request.deadline();
      Deadline d = parent == null ? new Deadline(start,750_000_000L)
          : new Deadline(parent.start(), Math.min(parent.budget(),
          start - parent.start() + 750_000_000L));
      var result=aggregate(d);
      try {
        return HttpResponse.text(200,"OK",result.get(d.remaining(),TimeUnit.NANOSECONDS));
      } catch (TimeoutException e) {
        return HttpResponse.text(503,"Service Unavailable","Dashboard deadline exceeded");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return HttpResponse.text(503,"Service Unavailable","Interrupted");
      } catch (ExecutionException | CancellationException e) {
        return HttpResponse.text(503,"Service Unavailable","Dependency unavailable");
      }
    }
    @Override public void close() { profiles.close(); activities.close(); }
}
```

## Listing 9.3 HttpRequest.java — compiled on JDK 21; exercised by LifecycleTest and 2 more (PDF page 123)

```text
import java.util.Map;
record HttpRequest(String method, String target,
    Map<String,String> headers, byte[] body,
    boolean keepAlive, Deadline deadline) {
  HttpRequest(String method, String target, Map<String,String> headers,
      byte[] body, boolean keepAlive) {
    this(method,target,headers,body,keepAlive,null);
  }
  HttpRequest withDeadline(Deadline d) {
    return new HttpRequest(method,target,headers,body,keepAlive,d);
  }
  HttpRequest {


       headers = Map.copyOf(headers);
       body = body.clone();
     }
     @Override public byte[] body() { return body.clone(); }
 }
```

## Block 11 (PDF page 124)

```text
 PASS independent branches overlap and combine
 PASS cancellation retains permit, bounded rejection and recovery
 PASS shutdown resolves never-started stages and returns running permits
 PASS expired stage skips work; exceptional stage releases permit
 PASS real TCP dashboard endpoint and connection drain
 PASS map, compose, combine, allOf and explicit fallback
```

## Listing 9.4 AsyncTest.java — compiled and run on JDK 21: all groups pass (PDF page 125)

```text
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class AsyncTest {
  static void check(boolean b,String m) { if(!b) throw new AssertionError(m); }
  static Deadline budget() { return Deadline.after(5,TimeUnit.SECONDS); }
  static void await(CountDownLatch l) throws InterruptedException {
    check(l.await(4,TimeUnit.SECONDS),"gate timeout");
  }
  static void overlap() throws Exception {
    var entered=new CountDownLatch(2); var release=new CountDownLatch(1);
    try(var d=new Dashboard(() -> { entered.countDown(); await(release); return "P"; },
        () -> { entered.countDown(); await(release); return "A"; })) {
      try {
        var f=d.aggregate(budget()); await(entered); check(!f.isDone(),"early completion");
        release.countDown(); check(f.get(4,TimeUnit.SECONDS).equals("P / A"),"result");
      } finally { release.countDown(); }
    }
    System.out.println("PASS independent branches overlap and combine");
  }
  static void ownership() throws Exception {
    var entered=new CountDownLatch(1); var release=new CountDownLatch(1);
    try(var w=new AsyncWork("test-",1,1,1)) {
      try {
        var f=w.submit(budget(),() -> {entered.countDown(); await(release); return 1;});
        await(entered); check(f.cancel(true),"cancel");
        check(w.available()==0,"permit returned early");
        var queued=w.submit(budget(),()->2);
        var rejected=w.submit(budget(),()->3);
        check(rejected.isCompletedExceptionally(),"rejection");
        release.countDown(); check(queued.get(4,TimeUnit.SECONDS)==2,"queued result");
        check(w.available()==1,"permit recovery");
      } finally {release.countDown();}
    }
    System.out.println("PASS cancellation retains permit, bounded rejection and recovery");
  }
  @SuppressWarnings("try")
  static void shutdown() throws Exception {
    var entered=new CountDownLatch(1); var release=new CountDownLatch(1);
    try(var w=new AsyncWork("test-",1,2,1)) {
      try {
        var f=w.submit(budget(),()->{entered.countDown();await(release);return 1;});
        await(entered); var q=w.submit(budget(),()->2);
        w.close(); check(q.isCompletedExceptionally(),"abandoned task unresolved");
        release.countDown(); check(w.awaitTermination(4,TimeUnit.SECONDS),"termination");
        check(f.isDone() && w.available()==1,"cleanup");


        } finally {release.countDown();}
      }
      System.out.println("PASS shutdown resolves never-started stages and returns running permits");
    }
    static void expiration() throws Exception {
      var calls=new AtomicInteger();
      try(var w=new AsyncWork("test-",1,1,1)) {
         var f=w.submit(new Deadline(System.nanoTime(),0),calls::incrementAndGet);
         try {f.get(4,TimeUnit.SECONDS);throw new AssertionError();}
         catch(ExecutionException e) {check(e.getCause() instanceof TimeoutException,"expiry");}
         check(calls.get()==0 && w.available()==1,"expired work ran");
         var bad=w.submit(budget(),()->{throw new IllegalStateException("test");});
         try {bad.get(4,TimeUnit.SECONDS);throw new AssertionError();}
         catch(ExecutionException e) {check(e.getCause() instanceof
               IllegalStateException,"failure");}
         check(w.available()==1,"failure cleanup");
      }
      System.out.println("PASS expired stage skips work; exceptional stage releases permit");
    }
    static void tcp() throws Exception {
      try(var d=new Dashboard(); var server=new
           DeadlineServer(0,ResourceRoutes.create(d),2,4,2000,10000)) {
         var loop=CancellationTest.start(server);
         try(var s=ServerTest.connect(server.port())) {
           ConcurrentTest.send(s,"/dashboard"); var response=PoolTest.response(s);
           check(response.contains("200 OK") && response.contains("profile / activity"),response);
         } finally {server.beginDrain();}
         loop.get(5,TimeUnit.SECONDS); check(server.awaitTermination(5,TimeUnit.SECONDS),"server drain");
      }
      System.out.println("PASS real TCP dashboard endpoint and connection drain");
    }
    static void composition() throws Exception {
      var a=new CompletableFuture<Integer>(); var b=new CompletableFuture<Integer>();
      var mapped=a.thenApply(x->x+1); var
           flat=a.thenCompose(x->CompletableFuture.completedFuture(x*2));
      var combined=a.thenCombine(b,Integer::sum); var all=CompletableFuture.allOf(a,b);
      a.complete(3); check(mapped.join()==4 && flat.join()==6 && !all.isDone(),"composition");
      b.complete(5); check(combined.join()==8 && all.isDone(),"combine");
      check(CompletableFuture.<Integer>failedFuture(new
           IllegalStateException()).exceptionally(e->7).join()==7,"fallback");
      System.out.println("PASS map, compose, combine, allOf and explicit fallback");
    }
    public static void main(String[] args) throws Exception {
      overlap();ownership();shutdown();expiration();tcp();composition(); }
}
```
