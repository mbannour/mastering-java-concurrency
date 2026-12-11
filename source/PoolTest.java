// Reconstructed for this edition from Chapter 6; not printed in full in the book. Author review required.
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
public class PoolTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  static FutureTask<Void> start(PoolServer s) {
    var f = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(f);
    return f;
  }
  /** Polls a condition that has no event to wait on, failing after three seconds. */
  static void until(BooleanSupplier condition) throws InterruptedException {
    long start = System.nanoTime();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(3))
        throw new AssertionError("condition timeout");
      Thread.sleep(2);
    }
  }
  /** The server closed this connection without answering: end of stream, or a reset. */
  static void refused(Socket s) throws IOException {
    try { check(s.getInputStream().read() == -1, "expected closure"); }
    catch (SocketException reset) { /* a reset also closes the transport */ }
  }
  /** Everything the server sends until it closes the connection. */
  static String response(Socket s) throws IOException {
    return new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
  }

  @SuppressWarnings("try")
  static void saturationAndReuse() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var worker = new AtomicReference<Thread>();
    var router = new Router.Builder().add("GET", "/gate", r -> {
      worker.set(Thread.currentThread());
      entered.countDown();
      try { if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("gate timeout"); }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "gate");
    }).add("GET", "/reuse", r -> HttpResponse.text(200, "OK",
        Boolean.toString(worker.get() == Thread.currentThread()))).build();
    try (var server = new PoolServer(0, router, 1, 1)) {
      var loop = start(server);
      try (var first = ServerTest.connect(server.port())) {
        ConcurrentTest.send(first, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "gate entered");
        try (var second = ServerTest.connect(server.port())) {
          ConcurrentTest.send(second, "/reuse");
          until(() -> server.queued() == 1);
          try (var third = ServerTest.connect(server.port())) { refused(third); }
          check(server.rejected() == 1 && server.owned() == 2, "bounded admission");
          check(worker.get().getName().startsWith("loom-pool-"), "named worker");
          System.out.println("PASS real TCP saturation and rejection");

          release.countDown();
          check(response(first).contains("200 OK"), "first response");
          check(response(second).endsWith("true"), "queued connection ran on the same worker");
          until(() -> server.owned() == 0);
          try (var next = ServerTest.connect(server.port())) {
            ConcurrentTest.send(next, "/reuse");
            check(response(next).endsWith("true"), "capacity recovered");
          }
          check(server.rejected() == 1, "no further rejection");
          System.out.println("PASS queued connection executes, worker reuse and recovery");
        }
      } finally {
        release.countDown();
        server.close();
      }
      loop.get(3, TimeUnit.SECONDS);
      check(server.awaitTermination(3, TimeUnit.SECONDS), "terminated");
    }
  }

  @SuppressWarnings("try")
  static void shutdownAccountsForQueued() throws Exception {
    var ready = new CountDownLatch(1);
    var stop = new CountDownLatch(1);
    var queuedRan = new CountDownLatch(1);
    var blocking = new Router.Builder().add("GET", "/gate", r -> {
      ready.countDown();
      try { stop.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "done");
    }).add("GET", "/queued", r -> {
      queuedRan.countDown();
      return HttpResponse.text(200, "OK", "queued");
    }).build();
    try (var server = new PoolServer(0, blocking, 1, 1)) {
      var loop = start(server);
      try (var first = ServerTest.connect(server.port())) {
        ConcurrentTest.send(first, "/gate");
        check(ready.await(3, TimeUnit.SECONDS), "active");
        try (var queued = ServerTest.connect(server.port())) {
          ConcurrentTest.send(queued, "/queued");
          until(() -> server.queued() == 1);
          server.close();
          refused(queued);
          refused(first);
          check(server.awaitTermination(3, TimeUnit.SECONDS), "pool termination");
          check(server.owned() == 0 && server.queued() == 0, "no abandoned sockets");
          check(queuedRan.getCount() == 1, "queued connection never dispatched");
        }
      } finally {
        stop.countDown();
        server.close();
      }
      loop.get(3, TimeUnit.SECONDS);
    }
    System.out.println("PASS shutdown closes queued and active sockets, registry drained");
  }

  static void futures() throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      Future<Integer> result = pool.submit(() -> 42);
      check(result.get(3, TimeUnit.SECONDS) == 42, "callable result");
      Future<?> bad = pool.submit(() -> { throw new IllegalStateException("lab"); });
      try {
        bad.get(3, TimeUnit.SECONDS);
        throw new AssertionError("expected failure");
      } catch (ExecutionException e) {
        check(e.getCause() instanceof IllegalStateException, "cause");
      }
    }
    System.out.println("PASS Callable result and Future failure propagation");
  }

  public static void main(String[] args) throws Exception {
    saturationAndReuse();
    shutdownAccountsForQueued();
    futures();
  }
}
