// Reconstructed for this edition from Chapter 5; not printed in full in the book. Author review required.
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class ConcurrentTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  static FutureTask<Void> start(ConcurrentServer server) {
    var task = new FutureTask<Void>(() -> { server.run(); return null; });
    Thread.ofPlatform().daemon().start(task);
    return task;
  }
  /** Writes one complete GET request for path, asking the server to close afterwards. */
  static void send(Socket s, String path) throws IOException {
    s.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n")
        .getBytes(StandardCharsets.US_ASCII));
  }
  static Router gate(CountDownLatch entered, CountDownLatch release) {
    return new Router.Builder().add("GET", "/gate", r -> {
      entered.countDown();
      try { if (!release.await(8, TimeUnit.SECONDS)) throw new AssertionError("gate timeout"); }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "gate");
    }).add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP")).build();
  }

  @SuppressWarnings("try")
  static void overlapAndShutdown() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var server = new ConcurrentServer(0, gate(entered, release), 2)) {
      var loop = start(server);
      try (var slow = ServerTest.connect(server.port())) {
        send(slow, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "slow handler entered");
        try (var fast = ServerTest.connect(server.port())) {
          send(fast, "/health");
          String reply = PoolTest.response(fast);
          check(reply.startsWith("HTTP/1.1 200 OK") && reply.endsWith("UP"), "fast response");
        }
        // The client sees EOF when the fast handler closes its socket, which happens just
        // before that connection leaves the registry; wait briefly for the deregistration.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (server.active() > 1 && System.nanoTime() < deadline) Thread.sleep(5);
        check(release.getCount() == 1 && server.active() == 1, "slow handler still blocked");
        System.out.println("PASS fast HTTP response while slow handler remains blocked");

        server.close();
        check(slow.getInputStream().read() == -1, "close() closes the active socket");
        loop.get(3, TimeUnit.SECONDS);
        check(!server.awaitDrained(20, TimeUnit.MILLISECONDS), "handler still running after close()");
      } finally {
        release.countDown();
      }
      check(server.awaitDrained(3, TimeUnit.SECONDS), "drained once the handler returns");
      check(server.active() == 0, "registry empty");
    }
    System.out.println("PASS shutdown closes transport; drain waits for handler cooperation");
  }

  @SuppressWarnings("try")
  static void capacity() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var server = new ConcurrentServer(0, gate(entered, release), 1)) {
      var loop = start(server);
      try (var first = ServerTest.connect(server.port())) {
        send(first, "/gate");
        check(entered.await(3, TimeUnit.SECONDS), "first admitted");
        try (var excess = ServerTest.connect(server.port())) { PoolTest.refused(excess); }
        check(server.active() == 1 && server.rejected() == 1 && server.admitted() == 1, "capacity");
        release.countDown();
        check(PoolTest.response(first).contains("200 OK"), "admitted connection served");
        check(server.awaitDrained(3, TimeUnit.SECONDS), "capacity restored");
        try (var next = ServerTest.connect(server.port())) {
          send(next, "/health");
          check(PoolTest.response(next).endsWith("UP"), "readmitted after recovery");
        }
        check(server.awaitDrained(3, TimeUnit.SECONDS), "second drain");
        check(server.admitted() == 2 && server.rejected() == 1, "admission totals");
      } finally {
        release.countDown();
        server.close();
      }
      loop.get(3, TimeUnit.SECONDS);
    }
    System.out.println("PASS capacity rejection and recovery");
  }

  static void lostUpdate() throws Exception {
    var count = new AtomicInteger();
    var barrier = new CyclicBarrier(2);
    Runnable split = () -> {
      int seen = count.get();
      try { barrier.await(3, TimeUnit.SECONDS); }
      catch (InterruptedException | BrokenBarrierException | TimeoutException e) { throw new AssertionError(e); }
      count.set(seen + 1);
    };
    var a = new FutureTask<Void>(split, null);
    var b = new FutureTask<Void>(split, null);
    Thread.ofPlatform().start(a);
    Thread.ofPlatform().start(b);
    a.get(4, TimeUnit.SECONDS);
    b.get(4, TimeUnit.SECONDS);
    check(count.get() == 1, "forced lost update");
    count.set(0);
    var x = Thread.ofPlatform().start(count::incrementAndGet);
    var y = Thread.ofPlatform().start(count::incrementAndGet);
    x.join();
    y.join();
    check(count.get() == 2, "atomic increment");
    System.out.println("PASS forced lost update and atomic correction");
  }

  public static void main(String[] args) throws Exception {
    overlapAndShutdown();
    capacity();
    lostUpdate();
  }
}
