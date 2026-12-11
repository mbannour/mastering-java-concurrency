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
