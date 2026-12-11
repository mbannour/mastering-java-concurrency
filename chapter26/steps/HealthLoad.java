// Closed-loop load on one running server: 16 clients, 50 requests each, a new connection per request, GET
// /health, three trials after one untimed warm-up pass. A reply counts only if it is 200 with body UP; anything
// else, or an I/O error, is a failed request. Goodput is checked replies per second. One host, loopback, three
// short trials: a demonstration of method, not a benchmark. Usage: HealthLoad --header | HealthLoad LABEL [PORT].
// Written for this edition.
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class HealthLoad {
  static final int CLIENTS = 16, REQUESTS = 50, TRIALS = 3;

  record Trial(double goodput, long p99Nanos, int failed) {}

  static boolean healthy(int port) {
    try (var socket = new Socket()) {
      socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 3000);
      socket.setSoTimeout(5000);
      socket.getOutputStream().write(("GET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
          .getBytes(StandardCharsets.US_ASCII));
      String reply = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
      return reply.startsWith("HTTP/1.1 200 ") && reply.endsWith("\r\n\r\nUP");
    } catch (IOException e) {
      return false;
    }
  }

  static Trial trial(int port, int perClient) throws Exception {
    var failed = new AtomicInteger();
    var start = new CountDownLatch(1);
    try (var clients = Executors.newFixedThreadPool(CLIENTS)) {
      List<Future<long[]>> results = new ArrayList<>();
      for (int i = 0; i < CLIENTS; i++) results.add(clients.submit(() -> {
        long[] times = new long[perClient];
        int ok = 0;
        start.await();
        for (int j = 0; j < perClient; j++) {
          long begin = System.nanoTime();
          if (healthy(port)) times[ok++] = System.nanoTime() - begin;
          else failed.incrementAndGet();
        }
        return Arrays.copyOf(times, ok);
      }));
      long begin = System.nanoTime();
      start.countDown();
      var samples = new ArrayList<Long>();
      for (var result : results) for (long t : result.get(60, TimeUnit.SECONDS)) samples.add(t);
      long elapsed = System.nanoTime() - begin;
      long[] times = samples.stream().mapToLong(Long::longValue).toArray();
      long p99 = times.length == 0 ? 0 : PerformanceLab.percentile(times, 0.99);
      return new Trial(times.length * 1e9 / elapsed, p99, failed.get());
    }
  }

  public static void main(String[] args) throws Exception {
    if (args.length > 0 && args[0].equals("--header")) {
      System.out.printf("%d clients x %d requests, three trials%n", CLIENTS, REQUESTS);
      System.out.printf("%-16s%24s%11s%10s%n", "", "goodput, requests/s", "median", "failed");
      System.out.printf("%-16s%8s%8s%8s%11s%10s%n", "server", "lowest", "median", "highest", "p99 ms", "requests");
      return;
    }
    String label = args.length > 0 ? args[0] : "server";
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    trial(port, 5);
    var trials = new ArrayList<Trial>();
    for (int i = 0; i < TRIALS; i++) trials.add(trial(port, REQUESTS));
    double[] goodput = trials.stream().mapToDouble(Trial::goodput).sorted().toArray();
    long[] p99 = trials.stream().mapToLong(Trial::p99Nanos).sorted().toArray();
    int failed = trials.stream().mapToInt(Trial::failed).sum();
    System.out.printf("%-16s%8.0f%8.0f%8.0f%11.1f%10d%n", label, goodput[0], goodput[1], goodput[2],
        p99[1] / 1e6, failed);
  }
}
