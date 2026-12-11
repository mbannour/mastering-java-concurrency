import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class PublicationTest {
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  static LiveConfig.Snapshot config(long v) {
    return new LiveConfig.Snapshot(v, "v"+v, v%2==0, Set.of("f"+v));
  }
  static void verify(LiveConfig.Snapshot s) { check(s.equals(config(s.version()))); }
  static void copy() {
    var set=new HashSet<>(Set.of("search"));
    var s=new LiveConfig.Snapshot(1,"name",false,set);
    set.clear(); check(s.features().equals(Set.of("search")));
    try { s.features().clear(); throw new AssertionError(); }
    catch(UnsupportedOperationException expected) { }
    byte[] bytes={42}; var req=new HttpRequest("POST","/echo",Map.of(),bytes,false);


      bytes[0]=0; req.body()[0]=0; check(req.body()[0]==42);
      System.out.println("PASS defensive copies and immutable snapshot");
   }
   static void concurrency(boolean virtual) throws Exception {
     var c=new LiveConfig(config(1)); var old=c.snapshot();
     var factory=virtual?Thread.ofVirtual().factory():Thread.ofPlatform().factory();
     try(var ex=Executors.newThreadPerTaskExecutor(factory)) {
        var start=new CountDownLatch(1); var jobs=new ArrayList<Future<?>>();
        for(int i=0;i<4;i++) { final int writer=i; jobs.add(ex.submit(()->{
             start.await(); for(int n=2+writer;n<=4001;n+=4) c.reload(config(n)); return null;
          })); }
        for(int i=0;i<4;i++) jobs.add(ex.submit(()->{
          start.await(); long last=0; for(int n=0;n<10000;n++) {
             var s=c.snapshot(); verify(s); check(s.version()>=last); last=s.version();
          } return null;
        }));
        start.countDown(); for(var f:jobs) f.get(10,TimeUnit.SECONDS);
     }
     check(c.snapshot().version()==4001 && old.equals(config(1)));
     check(!c.reload(config(2)));
     System.out.println("PASS coherent monotonic reload and old snapshot: "+(virtual?"virtual":"platform"));
   }
   static void context() throws Exception {
     try(var ex=Executors.newSingleThreadExecutor()) {
        ex.submit(()->{try {RequestContext.within(config(1),()->{
               check(RequestContext.current().version()==1);
               RequestContext.within(config(2),()->{check(RequestContext.current().version()== ⌋ 2);return null;});
               check(RequestContext.current().version()==1);throw new IllegalStateException();
             });}catch(IllegalStateException expected){} }).get();
        ex.submit(()->check(RequestContext.current()==null)).get();
     }
     System.out.println("PASS nested context restoration and pooled-worker cleanup");
   }
   static void tcp() throws Exception {
     var c=new LiveConfig(config(1));
     try(var d=new Dashboard(); var server=new DeadlineServer(0,ResourceRoutes.create(d,new
          RequestMetrics(),new SessionRegistry(64),c),2,4,2000,10000)) {
        var loop=CancellationTest.start(server);
        try {
          try(var s=ServerTest.connect(server.port()))
          {ConcurrentTest.send(s,"/config");check(PoolTest.response(s).contains( ⌋ "1:v1:false:f1"));}
          check(c.reload(config(2)));
          try(var s=ServerTest.connect(server.port()))
          {ConcurrentTest.send(s,"/config");check(PoolTest.response(s).contains( ⌋ "2:v2:true:f2"));}
        } finally {server.beginDrain();}


        loop.get(5,TimeUnit.SECONDS);check(server.awaitTermination(5,TimeUnit.SECONDS));
      }
      System.out.println("PASS real TCP live reload without restart");
    }
    static class Lazy {
      static final class Holder { static final Object VALUE=new Object(); }
      static Object get(){return Holder.VALUE;}
    }
    static void lazy() throws Exception {
      try(var ex=Executors.newVirtualThreadPerTaskExecutor()) {
        var jobs=new ArrayList<Future<Object>>();for(int
            i=0;i<100;i++)jobs.add(ex.submit(Lazy::get));
        Object first=jobs.getFirst().get();for(var f:jobs)check(f.get()==first);
      }
      System.out.println("PASS holder lazy initialization identity");
    }
    public static void main(String[] args) throws Exception
    {copy();concurrency(false);concurrency(true);context();tcp();lazy();}
}
