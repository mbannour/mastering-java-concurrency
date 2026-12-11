// Reconstructed for this edition from Chapter 7; not printed in full in the book. Author review required.
import java.net.SocketTimeoutException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
public class CancellationTest {
  static void check(boolean b, String m) { PoolTest.check(b, m); }
  static FutureTask<Void> start(DeadlineServer s) {
    var f = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(f);
    return f;
  }
  static Router gated(CountDownLatch entered, CountDownLatch release, AtomicInteger healthCalls) {
    return new Router.Builder().add("GET", "/gate", r -> {
      entered.countDown();
      try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "done");
    }).add("GET", "/health", r -> {
      healthCalls.incrementAndGet();
      return HttpResponse.text(200, "OK", "UP");
    }).build();
  }

  @SuppressWarnings("try")
  static void staleQueuedConnection() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var healthCalls = new AtomicInteger();
    try (var s = new DeadlineServer(0, gated(entered, release, healthCalls), 1, 1, 100, 10000)) {
      var loop = start(s);
      try (var a = ServerTest.connect(s.port())) {
        ConcurrentTest.send(a, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "entered");
        try (var b = ServerTest.connect(s.port())) {
          ConcurrentTest.send(b, "/health");
          PoolTest.until(() -> s.queued() == 1);
          // The server's queue deadline started at accept, before this one: once this expires, so has that.
          var later = Deadline.after(150, TimeUnit.MILLISECONDS);
          PoolTest.until(() -> later.remaining() == 0);
          release.countDown();
          check(PoolTest.response(a).contains("200 OK"), "active completes");
          PoolTest.refused(b);
          PoolTest.until(() -> s.owned() == 0);
          check(s.expired() == 1 && healthCalls.get() == 0, "expired without dispatch");
        }
      } finally {
        release.countDown();
        s.close();
      }
      loop.get(3, TimeUnit.SECONDS);
      check(s.awaitTermination(3, TimeUnit.SECONDS), "terminated");
    }
    System.out.println("PASS stale queued connection closed without dispatch");
  }

  @SuppressWarnings("try")
  static void gracefulDrain() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var healthCalls = new AtomicInteger();
    try (var s = new DeadlineServer(0, gated(entered, release, healthCalls), 1, 1, 3000, 10000)) {
      var loop = start(s);
      try (var a = ServerTest.connect(s.port())) {
        ConcurrentTest.send(a, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "entered");
        try (var b = ServerTest.connect(s.port())) {
          b.getOutputStream().write("GET /health HTTP/1.1\r\nHost: x\r\nConnection: keep-alive\r\n\r\n"
              .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
          PoolTest.until(() -> s.queued() == 1);
          s.beginDrain();
          loop.get(3, TimeUnit.SECONDS);
          check(s.draining(), "draining");
          release.countDown();
          check(PoolTest.response(a).contains("200 OK"), "active completes");
          String queued = PoolTest.response(b);
          check(queued.endsWith("UP") && queued.contains("Connection: close"), "queued completes without keep-alive");
          check(s.shutdownGracefully(2, 1), "graceful termination");
          check(s.owned() == 0 && s.expired() == 0 && healthCalls.get() == 1, "accepted work preserved");
        }
      } finally {
        release.countDown();
      }
    }
    System.out.println("PASS graceful drain preserves accepted work");
  }

  @SuppressWarnings("try")
  static void escalation() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var healthCalls = new AtomicInteger();
    try (var s = new DeadlineServer(0, gated(entered, release, healthCalls), 1, 1, 3000, 10000)) {
      var loop = start(s);
      try (var a = ServerTest.connect(s.port())) {
        ConcurrentTest.send(a, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "entered");
        try (var b = ServerTest.connect(s.port())) {
          ConcurrentTest.send(b, "/health");
          PoolTest.until(() -> s.queued() == 1);
          check(s.shutdownGracefully(0, 2), "forced termination of a cooperative handler");
          PoolTest.refused(a);
          PoolTest.refused(b);
          check(s.owned() == 0 && s.queued() == 0 && healthCalls.get() == 0, "no leak, queued never dispatched");
        }
      } finally {
        release.countDown();
      }
      loop.get(3, TimeUnit.SECONDS);
    }
    System.out.println("PASS escalation closes active and queued sockets");
  }

  static void futureCancellation() throws Exception {
    var ready = new CountDownLatch(1);
    var mayFinishCleanup = new CountDownLatch(1);
    var cleaned = new CountDownLatch(1);
    var interrupted = new AtomicBoolean();
    try (var pool = Executors.newSingleThreadExecutor()) {
      Future<?> f = pool.submit(() -> {
        try {
          ready.countDown();
          Thread.sleep(10_000);
        } catch (InterruptedException ex) {
          interrupted.set(true);
        } finally {
          try { mayFinishCleanup.await(5, TimeUnit.SECONDS); }
          catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
          cleaned.countDown();
        }
      });
      check(ready.await(3, TimeUnit.SECONDS), "task ready");
      check(f.cancel(true), "cancel accepted");
      check(f.isDone() && f.isCancelled(), "future done at once");
      check(cleaned.getCount() == 1, "cleanup not yet finished while the future reports done");
      try { f.get(); throw new AssertionError("expected cancellation"); }
      catch (CancellationException expected) { /* the future's state, not the task's */ }
      mayFinishCleanup.countDown();
      check(cleaned.await(3, TimeUnit.SECONDS) && interrupted.get(), "cooperative cleanup observed separately");
    }
    System.out.println("PASS Future cancellation and independent cleanup observation");
  }

  static void deadlineCannotReset() throws Exception {
    var expired = new Deadline(System.nanoTime() - TimeUnit.SECONDS.toNanos(1), TimeUnit.MILLISECONDS.toNanos(40));
    check(expired.remaining() == 0, "expired deadline has nothing left");
    try {
      expired.cap(TimeUnit.SECONDS.toNanos(2));
      throw new AssertionError("expired deadline granted a stage budget");
    } catch (SocketTimeoutException expected) { /* a stage cannot restart the clock */ }
    var shared = Deadline.after(300, TimeUnit.MILLISECONDS);
    long stage = shared.cap(TimeUnit.SECONDS.toNanos(2));
    check(stage > 0 && stage <= TimeUnit.MILLISECONDS.toNanos(300), "stage capped by what remains");
    try { Deadline.after(0, TimeUnit.MILLISECONDS); throw new AssertionError("zero budget accepted"); }
    catch (IllegalArgumentException expected) { /* a deadline must have a budget */ }
    System.out.println("PASS expired deadline cannot reset stage budget");
  }

  public static void main(String[] args) throws Exception {
    staleQueuedConnection();
    gracefulDrain();
    escalation();
    futureCancellation();
    deadlineCannotReset();
  }
}
