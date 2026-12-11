// Step 3: stopping with and without dropping, and a live configuration reload. VirtualServer.close() drops a
// request in progress; StepContainer.shutdownGracefully refuses new connections, lets the admitted request
// finish and returns true; switching maintenance on refuses /overview but not /health. Its own client.
// The one time figure includes the first request's cold start. Written for this edition.
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.*;

public class ContainerLab {
  record Reply(String status, String body) {
    static final Reply NONE = new Reply("", "");
    boolean none() { return status.isEmpty(); }
  }

  static Socket send(int port, String path) throws IOException {
    var socket = new Socket();
    socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2000);
    socket.setSoTimeout(5000);
    socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
        .getBytes(StandardCharsets.US_ASCII));
    return socket;
  }

  static Reply read(Socket socket) {
    try (socket; InputStream in = socket.getInputStream()) {
      String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      if (text.isEmpty()) return Reply.NONE;
      String status = text.substring("HTTP/1.1 ".length(), text.indexOf("\r\n"));
      return new Reply(status, text.substring(text.indexOf("\r\n\r\n") + 4));
    } catch (IOException e) {
      return Reply.NONE;
    }
  }

  static Reply get(int port, String path) {
    try { return read(send(port, path)); } catch (IOException refused) { return Reply.NONE; }
  }

  static void line(String label, String outcome) { System.out.printf("%-51s %s%n", label, outcome); }

  static Thread start(String name, Callable<?> body) {
    return Thread.ofPlatform().name(name).start(() -> {
      try { body.call(); } catch (Exception e) { throw new IllegalStateException(e); }
    });
  }

  static void abruptClose() throws Exception {
    var entered = new CountDownLatch(1);
    var router = new Router.Builder().add("GET", "/slow", r -> {
      entered.countDown();
      try { Thread.sleep(500); }
      catch (InterruptedException e) { return HttpResponse.text(503, "Service Unavailable", "Interrupted"); }
      return HttpResponse.text(200, "OK", "done");
    }).build();
    var server = new VirtualServer(0, router, 16);
    Thread acceptor = start("virtual-accept", () -> { server.run(); return null; });
    Socket client = send(server.port(), "/slow");
    entered.await();
    Thread.sleep(100);
    server.close();
    Reply reply = read(client);
    line("VirtualServer.close() with a request in progress:", reply.none() ? "the client got no reply" : "the client got " + reply.status());
    acceptor.join();
  }

  static void gracefulDrain() throws Exception {
    var entered = new CountDownLatch(1);
    var container = new StepContainer(0, 16, c -> { entered.countDown(); Thread.sleep(500); return "profile"; },
        c -> "activity", line -> { });
    Thread acceptor = start("container-accept", () -> { container.run(); return null; });
    long start = System.nanoTime();
    Socket client = send(container.port(), "/overview");
    entered.await();
    Thread.sleep(100);
    var drained = new CompletableFuture<Boolean>();
    var elapsed = new CompletableFuture<Double>();
    Thread shutdown = start("container-shutdown", () -> {
      drained.complete(container.shutdownGracefully(2000, 1000));
      elapsed.complete((System.nanoTime() - start) / 1e9);
      return null;
    });
    while (!container.stopping()) Thread.onSpinWait();
    Reply late = get(container.port(), "/health");
    line("container draining, a new connection:", late.none() ? "no reply" : late.status());
    Reply reply = read(client);
    shutdown.join();
    acceptor.join();
    line("shutdownGracefully(2 s) with a request in progress:", String.format("returned %s after %.1f s; the client got %s",
        drained.get(), elapsed.get(), reply.none() ? "no reply" : reply.status()));
  }

  static String describe(Reply reply, boolean withBody) {
    return reply.status() + (withBody ? " \"" + reply.body() + "\"" : "");
  }

  static void reload() throws Exception {
    var container = new StepContainer(0, 16, c -> "profile:" + c.id(), c -> "activity:" + c.id(), line -> { });
    Thread acceptor = start("container-accept", () -> { container.run(); return null; });
    Reply overview = get(container.port(), "/overview");
    Reply health = get(container.port(), "/health");
    System.out.printf("%-24s  /overview %s, /health %s%n", "configuration version 1:",
        describe(overview, !overview.status().startsWith("200")), describe(health, true));
    container.config.reload(new LiveConfig.Snapshot(2, "LoomServer", true, Set.of("search", "reports")));
    overview = get(container.port(), "/overview");
    health = get(container.port(), "/health");
    System.out.printf("%-24s  /overview %s, /health %s%n", "version 2 (maintenance):",
        describe(overview, !overview.status().startsWith("200")), describe(health, true));
    var recorded = container.telemetry.snapshot();
    System.out.println("application dispatches recorded: " + recorded.completed() + ", failed: " + recorded.failed());
    container.shutdownGracefully(1000, 1000);
    acceptor.join();
  }

  public static void main(String[] args) throws Exception {
    abruptClose();
    gracefulDrain();
    reload();
  }
}
