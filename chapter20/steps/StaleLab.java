// A connection whose budget (0.5 s) ends before its work (1 s): the late result is counted stale and dropped,
// and the reservation is returned only when the loop consumes it. Its own client; exact counts. Written for this edition.
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.*;
public class StaleLab {
  public static void main(String[] args) throws Exception {
    var workFinished = new CountDownLatch(1);
    var server = new ReactorServer(0, 8, 500, 2, 4, () -> {
      try {
        Thread.sleep(1000);
        return "late";
      } finally { workFinished.countDown(); }
    });
    try (var loop = Executors.newSingleThreadExecutor(); server) {
      loop.submit(() -> { server.run(); return null; });
      long start = System.nanoTime();
      try (var client = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
        client.setSoTimeout(5000);
        client.getOutputStream().write("GET /work HTTP/1.1\r\nHost: localhost\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        byte[] reply = client.getInputStream().readAllBytes();
        System.out.printf(Locale.ROOT, "client: connection closed with %s after %.1f s%n",
            reply.length == 0 ? "no reply" : "a reply", (System.nanoTime() - start) / 1e9);
      }
      report("at that moment:  ", server);
      workFinished.await(5, TimeUnit.SECONDS);
      // The worker has finished; the loop consumes its completion on its next pass.
      long settle = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
      while (server.availableReservations() < 6 && System.nanoTime() < settle) Thread.sleep(10);
      report("one second on:   ", server);
    }
    if (!server.awaitTermination(2, TimeUnit.SECONDS) || !server.awaitWorkers(2, TimeUnit.SECONDS))
      throw new IllegalStateException("server did not terminate");
  }
  static void report(String when, ReactorServer server) {
    System.out.println(when + "stale completions " + server.staleCompletions()
        + ", reservations available " + server.availableReservations() + " of 6");
  }
}
