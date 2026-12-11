// Reconstructed for this edition from Chapter 22; not printed in full in the book. Author review required.
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class VirtualServerTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  /** VirtualServer offers no event for "a connection was deregistered", so the test polls its count. */
  static void until(BooleanSupplier condition, String message) {
    long start = System.nanoTime();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5)) throw new AssertionError(message);
      Thread.yield();
    }
  }

  static Socket send(VirtualServer server, String path) throws IOException {
    var socket = ServerTest.connect(server.port());
    socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\n"
        + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    return socket;
  }

  static String response(Socket socket) throws IOException {
    return new String(socket.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
  }

  /** A connection closed with unread request bytes may end in a reset instead of a clean EOF. */
  static boolean closedWithoutResponse(Socket socket) {
    try { return socket.getInputStream().readAllBytes().length == 0; }
    catch (SocketException reset) { return true; }
    catch (IOException e) { throw new AssertionError(e); }
  }

  /** A route whose handler parks until the test releases it, recording the thread it ran on. */
  record Blocking(CountDownLatch entered, CountDownLatch release, AtomicReference<Thread> thread,
      CountDownLatch interrupted) {
    Blocking() {
      this(new CountDownLatch(1), new CountDownLatch(1), new AtomicReference<>(), new CountDownLatch(1));
    }
    HttpResponse handle(HttpRequest request) {
      thread.set(Thread.currentThread());
      entered.countDown();
      try {
        check(release.await(5, TimeUnit.SECONDS), "blocked handler was never released");
        return HttpResponse.text(200, "OK", "released");
      } catch (InterruptedException e) {
        interrupted.countDown();
        return HttpResponse.text(503, "Service Unavailable", "Interrupted");
      }
    }
  }

  static Router routes(Blocking blocking) {
    return new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/block", blocking::handle)
        .build();
  }

  static Thread start(VirtualServer server) {
    return Thread.ofPlatform().daemon().name("virtual-server-accept").start(() -> {
      try { server.run(); } catch (IOException e) { throw new AssertionError(e); }
    });
  }

  static void handlerAndProgress() throws Exception {
    var blocking = new Blocking();
    var server = new VirtualServer(0, routes(blocking), 8);
    Thread acceptor = start(server);
    try (server) {
      try (var slow = send(server, "/block")) {
        check(blocking.entered().await(5, TimeUnit.SECONDS), "blocking handler never started");
        String health = CacheTest.request(server.port(), "/health");
        check(health.startsWith("HTTP/1.1 200 ") && health.endsWith("\r\n\r\nUP"),
            "health check waited for the blocked handler");
        Thread handler = blocking.thread().get();
        check(handler.isVirtual(), "handler ran on a platform thread");
        check(handler.getName().startsWith("loom-vt-"), "handler thread is not named loom-vt-");
        blocking.release().countDown();
        check(response(slow).endsWith("\r\n\r\nreleased"), "blocked handler's response");
      }
      String notFound = CacheTest.request(server.port(), "/missing");
      check(notFound.startsWith("HTTP/1.1 404 "), "the shared router answers 404");
      until(() -> server.activeConnections() == 0, "connections were not deregistered");
    }
    acceptor.join(5000);
    check(!acceptor.isAlive(), "accept loop did not end after close");
    check(server.awaitTermination(5, TimeUnit.SECONDS), "virtual tasks did not terminate");
    System.out.println("PASS virtual HTTP handler and independent progress");
  }

  static void admissionAndShutdown() throws Exception {
    var blocking = new Blocking();
    var server = new VirtualServer(0, routes(blocking), 1);
    Thread acceptor = start(server);
    try (server) {
      String first = CacheTest.request(server.port(), "/health");
      check(first.endsWith("\r\n\r\nUP"), "first connection served");
      // The capacity-filling connection must not race the deregistration of the previous one.
      until(() -> server.activeConnections() == 0, "first connection was not deregistered");
      try (var filler = send(server, "/block")) {
        check(blocking.entered().await(5, TimeUnit.SECONDS), "capacity-filling handler never started");
        check(server.activeConnections() == 1, "one active connection");
        try (var refused = send(server, "/health")) {
          check(closedWithoutResponse(refused), "connection over capacity received a response");
        }
        check(server.rejected() == 1, "refusal was not counted");
        server.close();
        check(blocking.interrupted().await(5, TimeUnit.SECONDS), "close did not interrupt the handler");
        check(closedWithoutResponse(filler), "closed connection still received a response");
      }
      check(server.awaitTermination(5, TimeUnit.SECONDS), "virtual tasks did not terminate");
      check(server.activeConnections() == 0, "active registry not drained");
      check(server.stopping(), "server not stopping after close");
      acceptor.join(5000);
      check(!acceptor.isAlive(), "accept loop did not end after close");
      try (var late = ServerTest.connect(server.port())) {
        throw new AssertionError("listener still accepts after close: " + late);
      } catch (IOException expected) { }
    }
    System.out.println("PASS virtual admission refusal and shutdown cleanup");
  }

  static void laboratoryAccounting() throws Exception {
    var platform = VirtualThreadLab.trial(false, 32, 8, 20);
    check(platform.completed() == 32, "platform pool completed count");
    check(platform.peak() >= 1 && platform.peak() <= 8, "platform pool exceeded its eight workers");
    check(platform.nanos() >= TimeUnit.MILLISECONDS.toNanos(4 * 20),
        "32 tasks of 20 ms on eight workers need at least four rounds");
    var virtual = VirtualThreadLab.trial(true, 32, 8, 20);
    check(virtual.completed() == 32, "virtual completed count");
    check(virtual.peak() >= 1 && virtual.peak() <= 32, "virtual peak outside 1..32");
    check(virtual.nanos() >= TimeUnit.MILLISECONDS.toNanos(20), "a 20 ms task finished early");
    System.out.println("PASS comparative task laboratory accounting");
  }

  public static void main(String[] args) throws Exception {
    handlerAndProgress();
    admissionAndShutdown();
    laboratoryAccounting();
  }
}
