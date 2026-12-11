// Reconstructed for this edition from Chapter 9; not printed in full in the book. Author review required.
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class AsyncTest {
  static void check(boolean b, String m) { if (!b) throw new AssertionError(m); }
  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }
  static void await(CountDownLatch l) throws InterruptedException {
    check(l.await(4, TimeUnit.SECONDS), "gate timeout");
  }
  static <T> Throwable failure(CompletableFuture<T> f) throws Exception {
    try { f.get(4, TimeUnit.SECONDS); throw new AssertionError("expected failure"); }
    catch (ExecutionException e) { return e.getCause(); }
  }

  static void overlap() throws Exception {
    var bothRunning = new CyclicBarrier(2);
    Callable<String> profile = () -> { bothRunning.await(4, TimeUnit.SECONDS); return "P"; };
    Callable<String> activity = () -> { bothRunning.await(4, TimeUnit.SECONDS); return "A"; };
    try (var d = new Dashboard(profile, activity)) {
      check(d.aggregate(budget()).get(4, TimeUnit.SECONDS).equals("P / A"), "both branches ran at once");
      var response = d.handle(new HttpRequest("GET", "/dashboard", Map.of(), new byte[0], false));
      check(response.status() == 200 && new String(response.body(), StandardCharsets.UTF_8).equals("P / A"),
          "combined within the 750 ms endpoint cap");
    }
    System.out.println("PASS independent branches overlap and combine");
  }

  static void ownership() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var w = new AsyncWork("test-", 1, 1, 1)) {
      try {
        var f = w.submit(budget(), () -> { entered.countDown(); await(release); return 1; });
        await(entered);
        check(f.cancel(true) && f.isDone(), "future cancelled");
        check(w.available() == 0, "cancelling the future did not return the permit");
        var queued = w.submit(budget(), () -> 2);
        var rejected = w.submit(budget(), () -> 3);
        check(rejected.isCompletedExceptionally()
            && failure(rejected) instanceof RejectedExecutionException, "bounded queue rejects");
        release.countDown();
        check(queued.get(4, TimeUnit.SECONDS) == 2, "queued work runs once the permit is back");
        check(w.available() == 1, "permit recovery");
      } finally {
        release.countDown();
      }
    }
    System.out.println("PASS cancellation retains permit, bounded rejection and recovery");
  }

  @SuppressWarnings("try")
  static void shutdown() throws Exception {
    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var neverStarted = new AtomicInteger();
    try (var w = new AsyncWork("test-", 1, 2, 1)) {
      try {
        var running = w.submit(budget(), () -> { entered.countDown(); await(release); return 1; });
        await(entered);
        var q1 = w.submit(budget(), neverStarted::incrementAndGet);
        var q2 = w.submit(budget(), neverStarted::incrementAndGet);
        w.close();
        check(q1.isCompletedExceptionally() && q2.isCompletedExceptionally(), "abandoned stages resolved");
        check(failure(q1) instanceof RejectedExecutionException, "resolved as not executed");
        check(w.awaitTermination(4, TimeUnit.SECONDS), "termination");
        check(failure(running) instanceof InterruptedException, "running work interrupted");
        check(w.available() == 1 && neverStarted.get() == 0, "running permit returned, queued work never ran");
      } finally {
        release.countDown();
      }
    }
    System.out.println("PASS shutdown resolves never-started stages and returns running permits");
  }

  static void expiration() throws Exception {
    var calls = new AtomicInteger();
    try (var w = new AsyncWork("test-", 1, 1, 1)) {
      var expired = new Deadline(System.nanoTime() - TimeUnit.SECONDS.toNanos(1), 1);
      var f = w.submit(expired, calls::incrementAndGet);
      check(failure(f) instanceof TimeoutException, "expiry");
      check(calls.get() == 0 && w.available() == 1, "expired work did not run");
      var bad = w.submit(budget(), () -> { throw new IllegalStateException("test"); });
      check(failure(bad) instanceof IllegalStateException, "failure propagates");
      check(w.available() == 1, "failure cleanup");
    }
    System.out.println("PASS expired stage skips work; exceptional stage releases permit");
  }

  /** Reads exactly one response, so the connection can carry the next request. */
  static String readResponse(InputStream in) throws IOException {
    var head = new StringBuilder();
    while (!head.toString().endsWith("\r\n\r\n")) {
      int b = in.read();
      if (b < 0) throw new IOException("closed inside a response header");
      head.append((char) b);
    }
    int length = head.toString().lines().filter(l -> l.startsWith("Content-Length: "))
        .mapToInt(l -> Integer.parseInt(l.substring(16))).findFirst().orElse(0);
    return head + new String(in.readNBytes(length), StandardCharsets.UTF_8);
  }

  static void writeGet(Socket s, String path) throws IOException {
    s.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: x\r\nConnection: keep-alive\r\n\r\n")
        .getBytes(StandardCharsets.US_ASCII));
  }

  static void tcp() throws Exception {
    try (var d = new Dashboard()) {
      var router = new Router.Builder().add("GET", "/dashboard", d::handle).build();
      try (var server = new DeadlineServer(0, router, 2, 4, 2000, 10000)) {
        var loop = CancellationTest.start(server);
        try (var s = ServerTest.connect(server.port())) {
          writeGet(s, "/dashboard");
          String first = readResponse(s.getInputStream());
          check(first.startsWith("HTTP/1.1 200 OK") && first.endsWith("profile / activity")
              && first.contains("Connection: keep-alive"), first);
          server.beginDrain();
          writeGet(s, "/dashboard");
          String second = readResponse(s.getInputStream());
          check(second.endsWith("profile / activity") && second.contains("Connection: close"),
              "draining ends keep-alive: " + second);
          check(s.getInputStream().read() == -1, "connection closed after the drained response");
        } finally {
          server.beginDrain();
        }
        loop.get(5, TimeUnit.SECONDS);
        check(server.awaitTermination(5, TimeUnit.SECONDS), "server drain");
      }
    }
    System.out.println("PASS real TCP dashboard endpoint and connection drain");
  }

  static void composition() {
    var a = new CompletableFuture<Integer>();
    var b = new CompletableFuture<Integer>();
    var mapped = a.thenApply(x -> x + 1);
    var flat = a.thenCompose(x -> CompletableFuture.completedFuture(x * 2));
    var combined = a.thenCombine(b, Integer::sum);
    var all = CompletableFuture.allOf(a, b);
    a.complete(3);
    check(mapped.join() == 4 && flat.join() == 6 && !combined.isDone() && !all.isDone(), "composition");
    b.complete(5);
    check(combined.join() == 8 && all.isDone(), "combine");
    var failed = CompletableFuture.<Integer>failedFuture(new IllegalStateException("a fails"));
    check(failed.thenApply(x -> x + 1).isCompletedExceptionally(), "failure passes through thenApply");
    check(failed.exceptionally(e -> -1).join() == -1, "explicit fallback");
    System.out.println("PASS map, compose, combine, allOf and explicit fallback");
  }

  public static void main(String[] args) throws Exception {
    overlap();
    ownership();
    shutdown();
    expiration();
    tcp();
    composition();
  }
}
