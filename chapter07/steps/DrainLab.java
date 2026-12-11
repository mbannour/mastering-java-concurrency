// Section 7.5: shutdownGracefully three times, each with one request in flight: a handler that
// finishes during the grace period, one that stops when interrupted, and one that ignores
// interruption, which makes shutdown report false. Written for this edition.
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class DrainLab {
  interface Work { void run() throws InterruptedException; }

  static void finishesQuickly() throws InterruptedException { Thread.sleep(10); }
  static void waitsUntilInterrupted() throws InterruptedException { Thread.sleep(10_000); }

  static volatile boolean labOver;
  static void ignoresInterruption() {
    while (!labOver) {
      try { Thread.sleep(10); } catch (InterruptedException e) { /* ignored on purpose */ }
    }
  }

  static void scenario(String title, Work work, long graceSeconds, long forceSeconds) throws Exception {
    System.out.println(title);
    var entered = new CountDownLatch(1);
    var router = new Router.Builder().add("GET", "/work", r -> {
      entered.countDown();
      try { work.run(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "done");
    }).build();
    try (var server = new DeadlineServer(0, router, 1, 4, 2000, 10_000);
         var client = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
      Thread.ofPlatform().daemon().start(() -> {
        try { server.run(); } catch (IOException e) { throw new IllegalStateException(e); }
      });
      client.getOutputStream().write("GET /work HTTP/1.1\r\nHost: lab\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
      if (!entered.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("handler never ran");
      long start = System.nanoTime();
      boolean terminated = server.shutdownGracefully(graceSeconds, forceSeconds);
      System.out.printf("   shutdownGracefully returned %s after %.1f s%n", terminated,
          (System.nanoTime() - start) / 1e9);
      System.out.println("   the client received: " + reply(client));
    }
  }

  static String reply(Socket client) throws IOException {
    try {
      String text = new String(client.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
      return text.isEmpty() ? "end of stream, no reply" : text.lines().findFirst().orElseThrow();
    } catch (SocketException reset) {
      return "connection reset, no reply";
    }
  }

  public static void main(String[] args) throws Exception {
    scenario("A handler that finishes during the grace period:", DrainLab::finishesQuickly, 2, 1);
    scenario("A handler that waits, and stops when interrupted:", DrainLab::waitsUntilInterrupted, 0, 1);
    try {
      scenario("A handler that ignores interruption:", DrainLab::ignoresInterruption, 0, 1);
    } finally {
      labOver = true;
    }
  }
}
