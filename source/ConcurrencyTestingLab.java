import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.*;
// Test-only experiments; no fault-injection endpoint in the CLI server. Lines 12–31 and 84–94 are Listings 17.1 and 17.2; the rest was reconstructed for this edition from Chapter 17. Author review required.
final class ConcurrencyTestingLab {
  static void check(boolean ok) { if (!ok) throw new AssertionError(); }
  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
  static ExecutorService executor(boolean virtual) {
    return virtual ? Executors.newVirtualThreadPerTaskExecutor()
        : Executors.newFixedThreadPool(4);
  }
  static void race(boolean virtual) throws Exception {
    var counter = new AtomicInteger(100);
    var barrier = new CyclicBarrier(2);
    try (var ex = executor(virtual)) {
      Callable<Void> split = () -> {
        int old = counter.get();
        barrier.await(3, TimeUnit.SECONDS);
        counter.set(old + 1);
        return null;
      };
      var a = ex.submit(split); var b = ex.submit(split);
      a.get(5, TimeUnit.SECONDS); b.get(5, TimeUnit.SECONDS);
      check(counter.get() == 101);
      counter.set(100);
      a = ex.submit(() -> { counter.incrementAndGet(); return null; });
      b = ex.submit(() -> { counter.incrementAndGet(); return null; });
      a.get(5, TimeUnit.SECONDS); b.get(5, TimeUnit.SECONDS);
      check(counter.get() == 102);
    }
    System.out.println("PASS controlled split update and atomic repair: " + virtual);
  }
  static void phases(boolean virtual) throws Exception {
    var gate = new AdmissionGate(2);
    var phase = new Phaser(4);
    var active = new AtomicInteger();
    var peak = new AtomicInteger();
    var completed = new AtomicInteger();
    try (var ex = executor(virtual)) {
      var futures = new ArrayList<Future<?>>();
      for (int w=0; w<4; w++) futures.add(ex.submit(() -> {
        try {
          for (int round=0; round<100; round++) {
            int p = phase.arrive();
            phase.awaitAdvanceInterruptibly(p, 5, TimeUnit.SECONDS);
            check(gate.acquire(budget()));
            try {
              int n = active.incrementAndGet();
              try { peak.accumulateAndGet(n, Math::max); check(n<=2); }
              finally { active.decrementAndGet(); }
              completed.incrementAndGet();
            } finally { gate.release(); }
          }
        } finally { phase.arriveAndDeregister(); }
        return null;
      }));
      for (var f : futures) f.get(20, TimeUnit.SECONDS);
    }
    check(completed.get() == 400 && active.get() == 0 && gate.available() == 2);
    check(phase.isTerminated() && peak.get() >= 1 && peak.get() <= 2);
    System.out.println("PASS 100 phased rounds, 400 admissions, capacity and cleanup: "
        + virtual + ", peak=" + peak.get());
  }
  static void fault() throws Exception {
    var bulk = new Bulkhead(1);
    var metrics = new RequestMetrics();
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var calls = new AtomicInteger();
    var route = bulk.protect(r -> {
      if (calls.incrementAndGet()==1) {
        entered.countDown();
        try { check(release.await(5, TimeUnit.SECONDS)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
        throw new IllegalStateException("injected failure");
      }
      return HttpResponse.text(200,"OK","recovered");
    });
    var router = new Router.Builder().metrics(metrics).add("GET","/fault",route).build();
    try (var server = new DeadlineServer(0,router,2,4,2000,10000);
         var ex = Executors.newSingleThreadExecutor()) {
      var loop = CancellationTest.start(server);
      try {
        var first = ex.submit(() -> CacheTest.request(server,"/fault"));
        check(entered.await(3,TimeUnit.SECONDS));
        check(bulk.available()==0);
        check(CacheTest.request(server,"/fault").contains("503"));
        release.countDown();
        check(first.get(5,TimeUnit.SECONDS).contains("500"));
        check(CacheTest.request(server,"/fault").contains("recovered"));
        var s=metrics.snapshot();
        check(s.started()==3 && s.completed()==3 && s.active()==0 && s.failed()==2);
        check(bulk.available()==1 && bulk.rejected()==1);
      } finally { release.countDown(); server.beginDrain(); }
      loop.get(5,TimeUnit.SECONDS);
      check(server.awaitTermination(5,TimeUnit.SECONDS));
    }
    System.out.println("PASS real TCP injected failure, overload, permit and metrics recovery");
  }
  public static void main(String[] args) throws Exception {
    for (boolean v : new boolean[]{false,true}) { race(v); phases(v); }
    fault();
  }
}
