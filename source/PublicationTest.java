// Reconstructed for this edition from Chapter 11; not printed in full in the book. Author review required.
import java.util.*;
import java.util.concurrent.*;

public class PublicationTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static LiveConfig.Snapshot config(long version) {
    return new LiveConfig.Snapshot(version, "v" + version, version % 2 == 0, Set.of("f" + version));
  }

  static void verify(LiveConfig.Snapshot s) {
    check(s.equals(config(s.version())), "mixed snapshot " + s);
  }

  static void defensiveCopies() {
    var callerSet = new HashSet<>(Set.of("search"));
    var snapshot = new LiveConfig.Snapshot(1, "name", false, callerSet);
    callerSet.add("experimental");
    check(snapshot.features().equals(Set.of("search")), "caller's set reached the snapshot");
    try {
      snapshot.features().clear();
      throw new AssertionError("features are modifiable");
    } catch (UnsupportedOperationException expected) { }
    try {
      new LiveConfig.Snapshot(0, "name", false, Set.of());
      throw new AssertionError("version 0 accepted");
    } catch (IllegalArgumentException expected) { }
    check(LiveConfig.defaults().snapshot().describe().equals("1:LoomServer:false:reports,search"),
        "defaults");
    byte[] bytes = {42};
    var request = new HttpRequest("POST", "/echo", Map.of(), bytes, false);
    bytes[0] = 0;
    request.body()[0] = 0;
    check(request.body()[0] == 42, "request body copied");
    System.out.println("PASS defensive copies and immutable snapshot");
  }

  static void coherentReload(boolean virtual) throws Exception {
    var live = new LiveConfig(config(1));
    var old = live.snapshot();
    var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
    try (var executor = Executors.newThreadPerTaskExecutor(factory)) {
      var start = new CountDownLatch(1);
      var jobs = new ArrayList<Future<?>>();
      for (int i = 0; i < 4; i++) {
        int writer = i;
        jobs.add(executor.submit(() -> {
          start.await();
          for (int n = 2 + writer; n <= 4001; n += 4) live.reload(config(n));
          return null;
        }));
      }
      for (int i = 0; i < 4; i++) {
        jobs.add(executor.submit(() -> {
          start.await();
          long last = 0;
          for (int n = 0; n < 10_000; n++) {
            var s = live.snapshot();
            verify(s);
            check(s.version() >= last, "version went back");
            last = s.version();
          }
          return null;
        }));
      }
      start.countDown();
      for (var job : jobs) job.get(10, TimeUnit.SECONDS);
    }
    check(live.snapshot().version() == 4001, "highest version wins");
    check(old.equals(config(1)), "old snapshot unchanged");
    check(!live.reload(config(2)), "stale publisher refused");
    System.out.println("PASS coherent monotonic reload and old snapshot: "
        + (virtual ? "virtual" : "platform"));
  }

  static void contextRestoration() throws Exception {
    try (var worker = Executors.newSingleThreadExecutor()) {
      worker.submit(() -> {
        try {
          RequestContext.within(config(1), () -> {
            check(RequestContext.current().version() == 1, "outer binding");
            RequestContext.within(config(2), () -> {
              check(RequestContext.current().version() == 2, "inner binding");
              return null;
            });
            check(RequestContext.current().version() == 1, "outer restored");
            throw new IllegalStateException("handler failure");
          });
        } catch (IllegalStateException expected) { }
        return null;
      }).get(5, TimeUnit.SECONDS);
      worker.submit(() -> check(RequestContext.current() == null, "context leaked to the next task"))
          .get(5, TimeUnit.SECONDS);
    }
    check(RequestContext.current() == null, "caller thread unaffected");
    System.out.println("PASS nested context restoration and pooled-worker cleanup");
  }

  static Router configRouter(LiveConfig live) {
    return new Router.Builder()
        .add("GET", "/config", r -> RequestContext.within(live.snapshot(),
            () -> HttpResponse.text(200, "OK", RequestContext.current().describe())))
        .build();
  }

  static void liveReloadOverTcp() throws Exception {
    var live = new LiveConfig(config(1));
    FutureTask<Void> loop;
    try (var server = new ManagedServer(0, configRouter(live))) {
      loop = new FutureTask<Void>(() -> { server.run(); return null; });
      Thread.ofPlatform().daemon().start(loop);
      check(CacheTest.request(server, "/config").endsWith("\r\n\r\n1:v1:false:f1"), "version 1 served");
      check(live.reload(config(2)), "reload accepted");
      check(CacheTest.request(server, "/config").endsWith("\r\n\r\n2:v2:true:f2"), "version 2 served");
    }
    loop.get(5, TimeUnit.SECONDS);
    System.out.println("PASS real TCP live reload without restart");
  }

  static void holderIdentity() throws Exception {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var start = new CountDownLatch(1);
      var jobs = new ArrayList<Future<Object>>();
      for (int i = 0; i < 100; i++) jobs.add(executor.submit(() -> {
        start.await();
        return LazyService.instance();
      }));
      start.countDown();
      Object first = jobs.getFirst().get(5, TimeUnit.SECONDS);
      check(first != null, "instance created");
      for (var job : jobs) check(job.get(5, TimeUnit.SECONDS) == first, "one instance");
    }
    System.out.println("PASS holder lazy initialization identity");
  }

  public static void main(String[] args) throws Exception {
    defensiveCopies();
    coherentReload(false);
    coherentReload(true);
    contextRestoration();
    liveReloadOverTcp();
    holderIdentity();
  }
}
