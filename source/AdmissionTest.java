// Reconstructed for this edition from Chapter 8; not printed in full in the book. Author review required.
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
public class AdmissionTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  static HttpRequest request() { return new HttpRequest("GET", "/", Map.of(), new byte[0], false); }
  static HttpResponse ok() { return HttpResponse.text(200, "OK", "done"); }
  static void await(CountDownLatch latch) {
    try { check(latch.await(5, TimeUnit.SECONDS), "gate timeout"); }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
  static String get(int port, String path) throws Exception {
    try (var s = ServerTest.connect(port)) {
      ConcurrentTest.send(s, path);
      return PoolTest.response(s);
    }
  }

  static void isolation() throws Exception {
    var report = new Bulkhead(1);
    var search = new Bulkhead(1);
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var router = new Router.Builder()
        .add("GET", "/report", report.protect(r -> { entered.countDown(); await(release); return ok(); }))
        .add("GET", "/search", search.protect(r -> ok()))
        .add("GET", "/health", r -> ok()).build();
    try (var server = new DeadlineServer(0, router, 3, 4, 3000, 10000)) {
      var loop = CancellationTest.start(server);
      try (var a = ServerTest.connect(server.port())) {
        ConcurrentTest.send(a, "/report");
        await(entered);
        String busy = get(server.port(), "/report");
        check(busy.startsWith("HTTP/1.1 503 Service Unavailable") && busy.endsWith("Resource busy"), "503 when no permit");
        check(get(server.port(), "/search").startsWith("HTTP/1.1 200 OK"), "other bulkhead unaffected");
        check(get(server.port(), "/health").startsWith("HTTP/1.1 200 OK"), "unprotected route unaffected");
        release.countDown();
        check(PoolTest.response(a).startsWith("HTTP/1.1 200 OK"), "held report finishes");
        check(get(server.port(), "/report").startsWith("HTTP/1.1 200 OK"), "recovery");
        check(report.available() == 1 && report.rejected() == 1 && search.rejected() == 0, "permit accounting");
      } finally {
        release.countDown();
        server.beginDrain();
      }
      loop.get(5, TimeUnit.SECONDS);
      check(server.awaitTermination(5, TimeUnit.SECONDS), "termination");
    }
    System.out.println("PASS real TCP bulkhead rejection, isolated routes and recovery");
  }

  static void exceptionRecovery() {
    var gate = new Bulkhead(2);
    var failing = gate.protect(r -> { throw new IllegalStateException("dependency failed"); });
    for (int i = 0; i < 10; i++) {
      try {
        failing.handle(request());
        throw new AssertionError("expected the handler's exception");
      } catch (IllegalStateException expected) { /* the failure propagates; the permit must not leak */ }
    }
    check(gate.available() == 2 && gate.rejected() == 0, "no permit leaked by failures");
    check(gate.protect(r -> ok()).handle(request()).status() == 200, "still admits");
    System.out.println("PASS permit recovery after handler exception");
  }

  static void boundedPermits(boolean virtual) throws Exception {
    var bulkhead = new Bulkhead(2);
    var entered = new CountDownLatch(2);
    var release = new CountDownLatch(1);
    var guarded = bulkhead.protect(r -> { entered.countDown(); await(release); return ok(); });
    Thread.Builder threads = virtual ? Thread.ofVirtual() : Thread.ofPlatform();
    try {
      var holders = new ArrayList<FutureTask<HttpResponse>>();
      for (int i = 0; i < 2; i++) {
        var holder = new FutureTask<>(() -> guarded.handle(request()));
        holders.add(holder);
        threads.start(holder);
      }
      await(entered);
      check(bulkhead.available() == 0, "both permits held");
      var refusals = new ArrayList<FutureTask<HttpResponse>>();
      for (int i = 0; i < 100; i++) {
        var caller = new FutureTask<>(() -> guarded.handle(request()));
        refusals.add(caller);
        threads.start(caller);
      }
      for (var caller : refusals) check(caller.get(5, TimeUnit.SECONDS).status() == 503, "over-admission");
      check(bulkhead.available() == 0, "refusals took no permit");
      release.countDown();
      for (var holder : holders) check(holder.get(5, TimeUnit.SECONDS).status() == 200, "holders succeed");
      check(bulkhead.available() == 2 && bulkhead.rejected() == 100, "accounting");
    } finally {
      release.countDown();
    }
    System.out.println("PASS bounded permits and 100 rejections: " + (virtual ? "virtual" : "platform"));
  }

  static void tokenRefill() {
    var now = new AtomicLong();
    var bucket = new TokenBucket(3, 2, now::get);
    for (int i = 0; i < 3; i++) check(bucket.tryTake(), "initial burst");
    check(!bucket.tryTake(), "empty after the burst");
    now.addAndGet(250_000_000);
    check(!bucket.tryTake(), "half a token is not a token");
    now.addAndGet(250_000_000);
    check(bucket.tryTake() && !bucket.tryTake(), "one token after 500 ms");
    now.addAndGet(60_000_000_000L);
    for (int i = 0; i < 3; i++) check(bucket.tryTake(), "capped burst");
    check(!bucket.tryTake(), "a minute of silence refills to capacity, not beyond");
    var limited = bucket.protect(r -> ok());
    var refused = limited.handle(request());
    check(refused.status() == 429 && refused.reason().equals("Too Many Requests"), "429 mapping");
    now.addAndGet(500_000_000);
    check(limited.handle(request()).status() == 200, "admitted after refill");
    System.out.println("PASS deterministic token refill, burst cap and 429 mapping");
  }

  static void concurrentTokens() throws Exception {
    var bucket = new TokenBucket(10, 1, () -> 0L);
    var startTogether = new CountDownLatch(1);
    var takers = new ArrayList<FutureTask<Boolean>>();
    for (int i = 0; i < 100; i++) {
      var taker = new FutureTask<>(() -> { startTogether.await(); return bucket.tryTake(); });
      takers.add(taker);
      Thread.ofPlatform().start(taker);
    }
    startTogether.countDown();
    int admitted = 0;
    for (var taker : takers) if (taker.get(5, TimeUnit.SECONDS)) admitted++;
    check(admitted == 10, "exactly the capacity admitted, got " + admitted);
    System.out.println("PASS concurrent token accounting: 10 of 100 admitted");
  }

  public static void main(String[] args) throws Exception {
    isolation();
    exceptionRecovery();
    boundedPermits(false);
    boundedPermits(true);
    tokenRefill();
    concurrentTokens();
  }
}
