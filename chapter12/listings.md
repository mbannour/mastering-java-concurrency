# Chapter 12 — Concurrent Collections, Caching and Single-Flight Computation

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   // value is a report that takes ~300 ms to build
   return cache.computeIfAbsent(key, k -> buildReport(k));
```

## Block 2

```text
                                                      125



                                  ReportCache
         Owner                                                    Followers                     Loader
                                      monitor
                     miss: register
               1
                         flight

                                            2     miss: join flight

              3                        loader.call(), outside the monitor


                                                                wait on private
                                                           4
                                                                    future

              5                                        value

                      store entry;
              6
                      retire flight

              7                complete: same value
```

## Block 3 (PDF page 154)

```text
  var counts = new ConcurrentHashMap<String, LongAdder>();
  counts.computeIfAbsent("/report", k -> new LongAdder()).increment();
```

## Block 4 (PDF page 155)

```text
var listeners = new CopyOnWriteArrayList<>(List.of("A"));
var snapshot = listeners.iterator();
listeners.add("B");
// snapshot sees A only; current list contains A and B
```

## Listing 12.1 ReportCache.java — compiled on JDK 21; exercised by CacheTest (PDF page 155)

```text
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
/** Bounded FIFO cache; one synchronous loader per key, even during invalidation. */
final class ReportCache<K,V> {
  private record Entry<V>(V value, long written) {}
  private static final class Flight<V> {
    final CompletableFuture<V> result = new CompletableFuture<>();
    boolean invalidated;
  }
  private final Map<K,Entry<V>> entries = new LinkedHashMap<>();
  private final Map<K,Flight<V>> flights = new HashMap<>();
  private final int capacity, maxFlights;
  private final long ttl;
  private final LongSupplier clock;
  private long hits, joins, loads, evictions;
  record Stats(int entries, int flights, long hits, long joins,


       long loads, long evictions) {}
   ReportCache(int capacity, int maxFlights, long ttl, LongSupplier clock) {
     if (capacity <= 0 || maxFlights <= 0 || ttl <= 0)
         throw new IllegalArgumentException();
     this.capacity = capacity; this.maxFlights = maxFlights;
     this.ttl = ttl; this.clock = Objects.requireNonNull(clock);
   }
   V get(K key, Deadline deadline, Callable<V> loader) throws Exception {
     Objects.requireNonNull(key); Objects.requireNonNull(deadline);
     Objects.requireNonNull(loader);
     Flight<V> flight;
     boolean owner;
     synchronized (this) {
       if (deadline.remaining() == 0) throw new TimeoutException();
       Entry<V> entry = entries.get(key);
       if (entry != null) {
         if (clock.getAsLong() - entry.written() < ttl) {
           hits++; return entry.value();
         }
         entries.remove(key);
       }
       flight = flights.get(key);
       owner = flight == null;
       if (owner) {
         if (flights.size() >= maxFlights)
             throw new RejectedExecutionException("load capacity");
         flight = new Flight<>();
         flights.put(key, flight); loads++;
       } else {
         if (flight.invalidated)
             throw new RejectedExecutionException("invalidated load draining");
         joins++;
       }
     }
     if (!owner)
         return flight.result.get(deadline.remaining(), TimeUnit.NANOSECONDS);
     try {
       if (deadline.remaining() == 0) throw new TimeoutException();
       V value = Objects.requireNonNull(loader.call());
       synchronized (this) {
         if (!flight.invalidated) {
           if (entries.size() == capacity) {
             entries.remove(entries.keySet().iterator().next());
             evictions++;
           }
           entries.put(key, new Entry<>(value, clock.getAsLong()));
         }
         flights.remove(key);
       }
       flight.result.complete(value);


       return value;
     } catch (Throwable failure) {
       synchronized (this) { flights.remove(key, flight); }
       flight.result.completeExceptionally(failure);
       throw failure;
     }
   }
   synchronized void invalidate(K key) {
     entries.remove(key);
     Flight<V> flight = flights.get(key);
     if (flight != null) flight.invalidated = true;
   }
   synchronized Stats stats() {
     return new Stats(entries.size(), flights.size(), hits, joins, loads, evictions);
   }
```

## Block 6 (PDF page 158)

```text
                                   ReportCache
         Owner                                                  Administrator                  New caller
                                        monitor
                      register flight
               1
                          for K

                                                  invalidate(K):
                                             2
                                                     mark flight

                                             3                        get(K)

                                            4                   rejected: draining

                      load done: no
               5
                          insert


                                  no entry for K

                                             6                 get(K): fresh load
```

## Listing 12.2 CacheRoutes.java — compiled on JDK 21; exercised indirectly by ServerTest and 12 more test classes (PDF page 159)

```text
import java.util.concurrent.*;
final class CacheRoutes {
  private final ReportCache<Long,HttpResponse> cache = new ReportCache<>(
      16, 2, TimeUnit.SECONDS.toNanos(5), System::nanoTime);
  HttpResponse report(HttpRequest request, LiveConfig.Snapshot config) {
    Deadline deadline = request.deadline() == null
        ? Deadline.after(2, TimeUnit.SECONDS) : request.deadline();
    try {
      var response = cache.get(config.version(), deadline, () -> {
        Thread.sleep(100);
        return HttpResponse.text(200,"OK","Report version " + config.version());
      });
      if (deadline.remaining() == 0) throw new TimeoutException();
      return response;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return unavailable();
    } catch (Exception e) { return unavailable(); }
  }
  private HttpResponse unavailable() {
    return HttpResponse.text(503,"Service Unavailable","Report unavailable");
  }
  HttpResponse stats() { return HttpResponse.text(200,"OK",cache.stats().toString()); }
}
```

## Block 8 (PDF page 159)

```text
var cached = new CacheRoutes();
// On the router builder:
.add("GET", "/cached-report", r ->
    cached.report(r, config.snapshot()))
    .add("GET", "/cache-stats", r -> cached.stats())
```

## Listing 12.3 CacheTest.java — compiled and run on JDK 21: all groups pass (PDF page 160)

```text
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
final class CacheTest {
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
  static void waitFor(java.util.function.BooleanSupplier p) throws Exception {
    long start = System.nanoTime();
    while (!p.getAsBoolean()) {
      if (System.nanoTime()-start > TimeUnit.SECONDS.toNanos(3))
          throw new AssertionError("condition timeout");
      Thread.sleep(1);
    }
  }
  static void flight(boolean virtual) throws Exception {
    var c = new ReportCache<String,String>(2,1,100,()->0L);
    var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
    var n = new AtomicInteger();
    var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
    try (var ex = Executors.newThreadPerTaskExecutor(factory)) {
      try {
        var owner = ex.submit(()->c.get("a",budget(),()->{
          n.incrementAndGet(); entered.countDown();
          check(release.await(4,TimeUnit.SECONDS)); return "A";
        }));
        check(entered.await(3,TimeUnit.SECONDS));
        var jobs = new ArrayList<Future<String>>();
        for(int i=0;i<16;i++) jobs.add(ex.submit(()->c.get("a",budget(),()->{
          n.incrementAndGet(); return "wrong";
        })));
        waitFor(()->c.stats().joins()==16);
        try { c.get("b",budget(),()->"B"); throw new AssertionError(); }
        catch(RejectedExecutionException expected) { }
        try { c.get("a",Deadline.after(10,TimeUnit.MILLISECONDS),()->"wrong"); throw new
               AssertionError(); }
        catch(TimeoutException expected) { }
        check(c.stats().flights()==1);
        release.countDown(); check(owner.get().equals("A"));
        for(var f:jobs) check(f.get(3,TimeUnit.SECONDS).equals("A"));
        check(n.get()==1 && c.stats().flights()==0);
      } finally { release.countDown(); }
    }
    System.out.println("PASS single flight, overload and follower timeout: "+(virtual?"virtual":"platform"));
  }
  static void expiry() throws Exception {
    var time=new AtomicLong(); var c=new ReportCache<String,String>(2,2,10,time::get);
    check(c.get("a",budget(),()->"A").equals("A"));
    time.set(9); check(c.get("a",budget(),()->"wrong").equals("A"));
```

## Block 10 (PDF page 161)

```text
try {
  var old=ex.submit(()->c.get("a",budget(),()->{
    entered.countDown();check(release.await(4,TimeUnit.SECONDS));return "old";
  }));
  check(entered.await(3,TimeUnit.SECONDS));
  var follower=ex.submit(()->c.get("a",budget(),()->"wrong"));
  waitFor(()->c.stats().joins()==1);
  c.invalidate("a");
  try {c.get("a",budget(),()->"wrong");throw new AssertionError();}
  catch(RejectedExecutionException expected){}
  release.countDown();check(old.get().equals("old"));check(follower.get().equals( ⌋
```

## Block 11 (PDF page 161)

```text
  check(c.stats().entries()==0);
  check(c.get("a",budget(),()->"new").equals("new"));
  c.invalidate("a");check(c.stats().entries()==0);
} finally {release.countDown();}
```

## Block 12 (PDF page 161)

```text
   ↪  reload");
```

## Block 13 (PDF page 161)

```text
try {
  var owner=ex.submit(()->c.get("a",budget(),()->{
    entered.countDown();check(release.await(4,TimeUnit.SECONDS));throw new
        IllegalStateException("load");
  }));
  check(entered.await(3,TimeUnit.SECONDS));
  var follower=ex.submit(()->c.get("a",budget(),()->"wrong"));
  waitFor(()->c.stats().joins()==1);release.countDown();
  for(var f:List.of(owner,follower)) {
    try {f.get(3,TimeUnit.SECONDS);throw new AssertionError();}
    catch(ExecutionException expected){check(expected.getCause()!=null);}
  }
  check(c.stats().flights()==0 && c.stats().entries()==0);
  check(c.get("a",budget(),()->"ok").equals("ok"));
} finally {release.countDown();}
```

## Block 14 (PDF page 162)

```text
      System.out.println("PASS failed load reaches followers and permits retry");
    }
    static void collections() {
      var map=new ConcurrentHashMap<String,Integer>();
      map.computeIfAbsent("a",k->1);map.merge("a",2,Integer::sum);
      check(map.get("a")==3 && map.remove("a",3));
      var list=new CopyOnWriteArrayList<>(List.of("A"));var it=list.iterator();list.add("B");
      check(it.next().equals("A") && !it.hasNext() && list.size()==2);
      var q=new ConcurrentLinkedQueue<Integer>();q.offer(1);q.offer(2);check(q.poll()==1 &&
          q.poll()==2 && q.poll()==null);
      var bounded=new ArrayBlockingQueue<Integer>(1);check(bounded.offer(1) && !bounded.offer(2));
      System.out.println("PASS map atomic operations, snapshot iterator and queue bounds");
    }
    static String request(DeadlineServer server,String path) throws Exception {
      try(var s=ServerTest.connect(server.port())) {ConcurrentTest.send(s,path);return
            PoolTest.response(s);}
    }
    static void tcp() throws Exception {
      var config=LiveConfig.defaults();
      try(var d=new Dashboard();var server=new DeadlineServer(0,ResourceRoutes.create(d,new
          RequestMetrics(),new SessionRegistry(64),config),2,4,2000,10000)) {
        var loop=CancellationTest.start(server);
        try {
          check(request(server,"/cached-report").contains("Report version 1"));
          check(request(server,"/cached-report").contains("Report version 1"));
          check(request(server,"/cache-stats").contains("hits=1"));
          config.reload(PublicationTest.config(2));
          check(request(server,"/cached-report").contains("Report version 2"));
          check(request(server,"/cache-stats").contains("loads=2"));
        } finally {server.beginDrain();}
        loop.get(5,TimeUnit.SECONDS);check(server.awaitTermination(5,TimeUnit.SECONDS));
      }
      System.out.println("PASS real TCP cache hit and configuration-version separation");
    }
    public static void main(String[] args) throws Exception {
      flight(false);flight(true);expiry();invalidation();failure();collections();tcp();
    }
}
```

## Block 15 (PDF page 162)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build LoomServer 8080 4 16
# In another terminal, before the five-second TTL expires:
curl -i http://localhost:8080/cached-report
curl -i http://localhost:8080/cached-report
curl -i http://localhost:8080/cache-stats
```

## Block 16 (PDF page 163)

```text
PASS single flight, overload and follower timeout: platform
PASS single flight, overload and follower timeout: virtual
PASS exact TTL boundary and bounded FIFO eviction
PASS invalidation prevents stale publication and overlapping reload
PASS failed load reaches followers and permits retry
PASS map atomic operations, snapshot iterator and queue bounds
PASS real TCP cache hit and configuration-version separation
```

## Block 17 (PDF page 164)

```text
  • What is a cache stampede? Concurrent misses trigger redundant expensive computation.
  • Why use a private Future? Followers can wait without gaining cancellation or completion
    authority.
  • Is computeIfAbsent suitable for arbitrary remote calls? Keep its mapping computation short;
    use an external loading boundary for slow work.
  • Is a ConcurrentHashMap iterator a snapshot? No, it is weakly consistent.
  • What is the difference between eviction and expiration? Eviction removes entries for capac-
    ity/policy; expiration makes data too old to serve.
  • Does invalidation terminate work? Not automatically; our policy suppresses publication and
    lets the owner drain.
  • Does a bounded entry count bound heap bytes? No; values, keys, flights and waiters also
    consume memory.
  • Why use versioned keys? Separate results computed under distinct immutable configura-
    tions.
  • What is the main trade-off of synchronous single-flight? Followers consume waiting execu-
    tion contexts; a stuck owner delays all same-key followers.
  • Why not hold the monitor while loading? Uncontrolled work would serialize unrelated keys
    and could create liveness failures.
```
