import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class CancellationTest {
  static void check(boolean b,String m) { PoolTest.check(b,m); }
  static FutureTask<Void> start(DeadlineServer s) {
    var f = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(f); return f;
  }
  static Router gated(CountDownLatch entered, CountDownLatch release) {
    return new Router.Builder().add("GET","/gate",r->{
       entered.countDown();
       try { release.await(); } catch(InterruptedException e){Thread.currentThread().interrupt();}
       return HttpResponse.text(200,"OK","done");
    }).add("GET","/health",r->HttpResponse.text(200,"OK","UP")).build();
  }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    var entered=new CountDownLatch(1); var release=new CountDownLatch(1);
    try(var s=new DeadlineServer(0,gated(entered,release),1,1,100,10000)) {
       var loop=start(s);
       try(var a=ServerTest.connect(s.port())) {
         ConcurrentTest.send(a,"/gate"); check(entered.await(3,TimeUnit.SECONDS),"entered");
         try(var b=ServerTest.connect(s.port())) {
           ConcurrentTest.send(b,"/health"); PoolTest.until(()->s.queued()==1);
           Thread.sleep(180); release.countDown();
           check(PoolTest.response(a).contains("200 OK"),"active completes");
           PoolTest.refused(b); check(s.expired()==1,"expired count");
         }
       } finally { release.countDown(); s.close(); }
       loop.get(3,TimeUnit.SECONDS); check(s.awaitTermination(3,TimeUnit.SECONDS),"terminated");
    }
    System.out.println("PASS stale queued connection closed without dispatch");
    var e2=new CountDownLatch(1); var r2=new CountDownLatch(1);


        try(var s=new DeadlineServer(0,gated(e2,r2),1,1,3000,10000)) {
          var loop=start(s);
          try(var a=ServerTest.connect(s.port())) {
            ConcurrentTest.send(a,"/gate"); check(e2.await(3,TimeUnit.SECONDS),"entered");
            try(var b=ServerTest.connect(s.port())) {
              ConcurrentTest.send(b,"/health"); PoolTest.until(()->s.queued()==1);
              s.beginDrain(); loop.get(3,TimeUnit.SECONDS); r2.countDown();
              check(PoolTest.response(a).contains("200 OK"),"active completes");
              check(PoolTest.response(b).endsWith("UP"),"queued completes");
              check(s.shutdownGracefully(2,1),"graceful termination");
            }
          } finally { r2.countDown(); }
        }
        System.out.println("PASS graceful drain preserves accepted work");
        var e3=new CountDownLatch(1); var r3=new CountDownLatch(1);
        try(var s=new DeadlineServer(0,gated(e3,r3),1,1,3000,10000)) {
          var loop=start(s);
          try(var a=ServerTest.connect(s.port())) {
            ConcurrentTest.send(a,"/gate"); check(e3.await(3,TimeUnit.SECONDS),"entered");
            try(var b=ServerTest.connect(s.port())) {
              PoolTest.until(()->s.queued()==1);
              check(s.shutdownGracefully(0,2),"forced termination");
              PoolTest.refused(a); PoolTest.refused(b); check(s.owned()==0,"no leak");
            }
          } finally { r3.countDown(); }
          loop.get(3,TimeUnit.SECONDS);
        }
        System.out.println("PASS escalation closes active and queued sockets");
        var ready=new CountDownLatch(1); var cleaned=new CountDownLatch(1);
        var interrupted=new AtomicBoolean();
        try(var pool=Executors.newSingleThreadExecutor()) {
          Future<?> f=pool.submit(()->{try { ready.countDown(); Thread.sleep(10000); }
            catch(InterruptedException ex){interrupted.set(true);
              Thread.currentThread().interrupt();}
            finally{cleaned.countDown();}});
          check(ready.await(3,TimeUnit.SECONDS),"task ready");
          check(f.cancel(true),"cancel accepted");
          try { f.get(); throw new AssertionError(); } catch(CancellationException expected){}
          check(cleaned.await(3,TimeUnit.SECONDS)&&interrupted.get(),"cooperative cleanup");
        }
        System.out.println("PASS Future cancellation and independent cleanup observation");
        var d=Deadline.after(40,TimeUnit.MILLISECONDS);
        Thread.sleep(60);
        try { d.cap(TimeUnit.SECONDS.toNanos(2)); throw new AssertionError(); }
        catch(SocketTimeoutException expected){}
        System.out.println("PASS expired deadline cannot reset stage budget");
    }
}
