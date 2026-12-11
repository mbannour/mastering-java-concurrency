# Chapter 11 — Sharing Objects, Immutability and Safe Publication

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   private Config config;                                    // loaded once, on demand

   Config get() {
       if (config == null) {
           synchronized (this) {
               if (config == null) config = load();
           }
       }
       return config;
   }
```

## Listing 11.1 Escaping.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 142)

```text
 final class Escaping {
   static volatile Escaping current;
   final int limit;
   Escaping() {
     current = this;
     limit = 64;
   }
 }



     Constructing thread                      Escaping object                         Reader thread

                   1         current = this


                                             limit = 0 (default)

                                                         2        current.limit → 0

                   3            limit = 64


                                                 limit = 64


                                Construct fully, then publish from a factory.
```

## Listing 11.2 LiveConfig.java — compiled on JDK 21; exercised by PublicationTest and 1 more (PDF page 144)

```text
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
final class LiveConfig {
  record Snapshot(long version, String name,
      boolean maintenance, Set<String> features) {
    Snapshot {
      if (version < 1 || name == null || name.isBlank())
          throw new IllegalArgumentException("invalid config");
      features = Set.copyOf(features);
    }
    String describe() {
      return version + ":" + name + ":" + maintenance + ":"
          + String.join(",", new java.util.TreeSet<>(features));
    }
  }
  private final AtomicReference<Snapshot> current;
  LiveConfig(Snapshot initial) {
    current = new AtomicReference<>(Objects.requireNonNull(initial));
  }
  Snapshot snapshot() { return current.get(); }
  boolean reload(Snapshot next) {
    Objects.requireNonNull(next);
    for (;;) {
      Snapshot old = current.get();
      if (next.version() <= old.version()) return false;
      if (current.compareAndSet(old, next)) return true;


      }
    }
    static LiveConfig defaults() {
      return new LiveConfig(new Snapshot(1, "LoomServer", false,
          Set.of("search", "reports")));
    }
}
```

## Listing 11.3 RequestContext.java — compiled on JDK 21; exercised by PublicationTest (PDF page 145)

```text
import java.util.function.Supplier;
import java.util.Objects;
final class RequestContext {
  private static final ThreadLocal<LiveConfig.Snapshot> LOCAL =
      new ThreadLocal<>();
  static LiveConfig.Snapshot current() { return LOCAL.get(); }
  static <T> T within(LiveConfig.Snapshot value, Supplier<T> action) {
    Objects.requireNonNull(value);
    Objects.requireNonNull(action);
    var previous = LOCAL.get();
    LOCAL.set(value);
    try { return action.get(); }
    finally {
      if (previous == null) LOCAL.remove();
      else LOCAL.set(previous);
    }
  }
}
```

## Listing 11.4 LazyService.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 146)

```text
final class LazyService {
  private static class Holder {
    static final Object INSTANCE = new Object();
  }
  static Object instance() { return Holder.INSTANCE; }
}
```

## Listing 11.5 ResourceRoutes.java — snapshot for this chapter; the final version is in Appendix G (PDF page 146)

```text
final class ResourceRoutes {
  private ResourceRoutes() {}
  static Router create(Dashboard dashboard) {
    return create(dashboard, new RequestMetrics(), new SessionRegistry(64));
  }
  static Router create(Dashboard dashboard, RequestMetrics metrics, SessionRegistry sessions) {
    return create(dashboard, metrics, sessions, LiveConfig.defaults());
  }
  static Router create(Dashboard dashboard, RequestMetrics metrics, SessionRegistry sessions,
      LiveConfig config) {
    var reports = new Bulkhead(2);
    var search = new Bulkhead(3);
    var rate = new TokenBucket(5, 2, System::nanoTime);
    return new Router.Builder().metrics(metrics)
        .add("GET", "/config", r -> RequestContext.within(config.snapshot(),
        () -> HttpResponse.text(200,"OK",RequestContext.current().describe())))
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

## Listing 11.6 PublicationTest.java — compiled and run on JDK 21: all groups pass (PDF page 147)

```text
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

PASS defensive copies and immutable snapshot
PASS coherent monotonic reload and old snapshot: platform
PASS coherent monotonic reload and old snapshot: virtual
PASS nested context restoration and pooled-worker cleanup
PASS real TCP live reload without restart
PASS holder lazy initialization identity
```
