// Reconstructed for this edition from Chapter 12; not printed in full in the book. Author review required.
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

public class CacheTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }

  /** The cache offers no event for "a follower has joined", so the test polls its statistics. */
  static void waitFor(BooleanSupplier condition) {
    long start = System.nanoTime();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(3))
        throw new AssertionError("condition timeout");
      Thread.yield();
    }
  }

  /** One GET over a new loopback connection; returns everything the server sent. */
  static String request(int port, String path) throws IOException {
    try (var socket = ServerTest.connect(port)) {
      socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\n"
          + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
      return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
    }
  }

  static String request(ManagedServer server, String path) throws IOException {
    return request(server.port(), path);
  }

  static String request(DeadlineServer server, String path) throws IOException {
    return request(server.port(), path);
  }

  static void singleFlight(boolean virtual) throws Exception {
    var cache = new ReportCache<String, String>(2, 1, 100, () -> 0L);
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var loaderCalls = new AtomicInteger();
    var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
    try (var executor = Executors.newThreadPerTaskExecutor(factory)) {
      try {
        var owner = executor.submit(() -> cache.get("a", budget(), () -> {
          loaderCalls.incrementAndGet();
          entered.countDown();
          check(release.await(4, TimeUnit.SECONDS), "owner never released");
          return "A";
        }));
        check(entered.await(3, TimeUnit.SECONDS), "owner never started loading");
        var followers = new ArrayList<Future<String>>();
        for (int i = 0; i < 16; i++) followers.add(executor.submit(() -> cache.get("a", budget(), () -> {
          loaderCalls.incrementAndGet();
          return "wrong";
        })));
        waitFor(() -> cache.stats().joins() == 16);
        try {
          cache.get("b", budget(), () -> "B");
          throw new AssertionError("second flight admitted beyond maxFlights");
        } catch (RejectedExecutionException expected) { }
        try {
          cache.get("a", Deadline.after(10, TimeUnit.MILLISECONDS), () -> "wrong");
          throw new AssertionError("follower ignored its deadline");
        } catch (TimeoutException expected) { }
        check(cache.stats().flights() == 1, "the timed-out follower did not cancel the flight");
        release.countDown();
        check(owner.get(3, TimeUnit.SECONDS).equals("A"), "owner value");
        for (var follower : followers) check(follower.get(3, TimeUnit.SECONDS).equals("A"), "follower value");
        check(loaderCalls.get() == 1, "exactly one load");
        check(cache.stats().flights() == 0 && cache.stats().entries() == 1, "flight ended, entry stored");
      } finally { release.countDown(); }
    }
    System.out.println("PASS single flight, overload and follower timeout: "
        + (virtual ? "virtual" : "platform"));
  }

  static void expiryAndEviction() throws Exception {
    var time = new AtomicLong();
    var loads = new AtomicInteger();
    var cache = new ReportCache<String, String>(2, 2, 10, time::get);
    check(cache.get("a", budget(), () -> "A" + loads.incrementAndGet()).equals("A1"), "first load");
    time.set(9);
    check(cache.get("a", budget(), () -> "wrong").equals("A1"), "fresh at ttl - 1");
    time.set(10);
    check(cache.get("a", budget(), () -> "A" + loads.incrementAndGet()).equals("A2"), "expired at ttl");
    check(cache.get("b", budget(), () -> "B").equals("B"), "second entry");
    check(cache.get("a", budget(), () -> "wrong").equals("A2"), "hit does not reorder");
    check(cache.get("c", budget(), () -> "C").equals("C"), "third entry");
    check(cache.stats().evictions() == 1 && cache.stats().entries() == 2, "bounded by capacity");
    check(cache.get("b", budget(), () -> "wrong").equals("B"), "b survived; a was oldest");
    check(cache.get("a", budget(), () -> "A" + loads.incrementAndGet()).equals("A3"), "a was evicted");
    var stats = cache.stats();
    check(stats.entries() == 2 && stats.evictions() == 2 && stats.flights() == 0, "final stats " + stats);
    System.out.println("PASS exact TTL boundary and bounded FIFO eviction");
  }

  static void invalidation() throws Exception {
    var cache = new ReportCache<String, String>(2, 2, 100, () -> 0L);
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      try {
        var stale = executor.submit(() -> cache.get("a", budget(), () -> {
          entered.countDown();
          check(release.await(4, TimeUnit.SECONDS), "owner never released");
          return "old";
        }));
        check(entered.await(3, TimeUnit.SECONDS), "owner never started loading");
        var follower = executor.submit(() -> cache.get("a", budget(), () -> "wrong"));
        waitFor(() -> cache.stats().joins() == 1);
        cache.invalidate("a");
        try {
          cache.get("a", budget(), () -> "wrong");
          throw new AssertionError("a reload overlapped the invalidated flight");
        } catch (RejectedExecutionException expected) { }
        release.countDown();
        check(stale.get(3, TimeUnit.SECONDS).equals("old"), "owner keeps its value");
        check(follower.get(3, TimeUnit.SECONDS).equals("old"), "waiting follower gets the owner's value");
        check(cache.stats().entries() == 0 && cache.stats().flights() == 0, "stale value not stored");
        check(cache.get("a", budget(), () -> "new").equals("new"), "next get loads afresh");
        cache.invalidate("a");
        check(cache.stats().entries() == 0, "invalidate removes a stored entry");
      } finally { release.countDown(); }
    }
    System.out.println("PASS invalidation prevents stale publication and overlapping reload");
  }

  static void failedLoad() throws Exception {
    var cache = new ReportCache<String, String>(2, 2, 100, () -> 0L);
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      try {
        Future<String> owner = executor.submit(() -> cache.get("a", budget(), () -> {
          entered.countDown();
          check(release.await(4, TimeUnit.SECONDS), "owner never released");
          throw new IllegalStateException("backend down");
        }));
        check(entered.await(3, TimeUnit.SECONDS), "owner never started loading");
        Future<String> follower = executor.submit(() -> cache.get("a", budget(), () -> "wrong"));
        waitFor(() -> cache.stats().joins() == 1);
        release.countDown();
        for (var caller : List.of(owner, follower)) {
          try {
            caller.get(3, TimeUnit.SECONDS);
            throw new AssertionError("failure was not delivered");
          } catch (ExecutionException expected) {
            check(expected.getCause() != null, "failure has a cause");
          }
        }
        check(cache.stats().flights() == 0 && cache.stats().entries() == 0, "failure not cached");
        check(cache.get("a", budget(), () -> "ok").equals("ok"), "retry succeeds");
      } finally { release.countDown(); }
    }
    System.out.println("PASS failed load reaches followers and permits retry");
  }

  static void collectionContracts() throws Exception {
    var map = new ConcurrentHashMap<String, Integer>();
    map.computeIfAbsent("a", k -> 1);
    map.merge("a", 2, Integer::sum);
    check(map.get("a") == 3 && !map.remove("a", 1) && map.remove("a", 3), "atomic map operations");
    var list = new CopyOnWriteArrayList<>(List.of("A"));
    var iterator = list.iterator();
    list.add("B");
    check(iterator.next().equals("A") && !iterator.hasNext() && list.size() == 2, "snapshot iterator");
    var unbounded = new ConcurrentLinkedQueue<Integer>();
    unbounded.offer(1);
    unbounded.offer(2);
    check(unbounded.poll() == 1 && unbounded.poll() == 2 && unbounded.poll() == null, "FIFO queue");
    var bounded = new ArrayBlockingQueue<Integer>(1);
    check(bounded.offer(1) && !bounded.offer(2), "bounded queue refuses");
    check(!bounded.offer(3, 10, TimeUnit.MILLISECONDS), "bounded queue times out");
    System.out.println("PASS map atomic operations, snapshot iterator and queue bounds");
  }

  static Router cacheRouter(LiveConfig config) {
    var cached = new CacheRoutes();
    return new Router.Builder()
        .add("GET", "/cached-report", r -> cached.report(r, config.snapshot()))
        .add("GET", "/cache-stats", r -> cached.stats())
        .build();
  }

  static void cacheOverTcp() throws Exception {
    var config = LiveConfig.defaults();
    FutureTask<Void> loop;
    try (var server = new ManagedServer(0, cacheRouter(config))) {
      loop = new FutureTask<Void>(() -> { server.run(); return null; });
      Thread.ofPlatform().daemon().start(loop);
      check(request(server, "/cached-report").endsWith("Report version 1"), "first report");
      check(request(server, "/cached-report").endsWith("Report version 1"), "second report");
      String stats = request(server, "/cache-stats");
      check(stats.contains("hits=1") && stats.contains("loads=1"), "one load, one hit: " + stats);
      check(config.reload(PublicationTest.config(2)), "reload");
      check(request(server, "/cached-report").endsWith("Report version 2"), "new version, new key");
      stats = request(server, "/cache-stats");
      check(stats.contains("entries=2") && stats.contains("loads=2"), "separate entries: " + stats);
    }
    loop.get(5, TimeUnit.SECONDS);
    System.out.println("PASS real TCP cache hit and configuration-version separation");
  }

  public static void main(String[] args) throws Exception {
    singleFlight(false);
    singleFlight(true);
    expiryAndEviction();
    invalidation();
    failedLoad();
    collectionContracts();
    cacheOverTcp();
  }
}
