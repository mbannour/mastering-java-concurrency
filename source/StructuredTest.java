// Written for this edition from Chapter 23: it exercises RequestScope and StructuredServer. Author review required.
import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class StructuredTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }

  /** Counts children that are still running and children that observed an interrupt. */
  static final class Children {
    final AtomicInteger running = new AtomicInteger();
    final AtomicInteger interrupted = new AtomicInteger();
    final CountDownLatch started = new CountDownLatch(2);

    /** A child that blocks until it is interrupted; it never completes on its own. */
    Callable<String> untilInterrupted() {
      return () -> {
        running.incrementAndGet();
        started.countDown();
        try {
          new CountDownLatch(1).await();
          throw new AssertionError("unreachable");
        } catch (InterruptedException e) {
          interrupted.incrementAndGet();
          throw e;
        } finally { running.decrementAndGet(); }
      };
    }
  }

  static VirtualServer serve(Router router) throws IOException {
    var server = new VirtualServer(0, router, 16);
    Thread.ofPlatform().daemon().name("structured-accept").start(() -> {
      try { server.run(); } catch (IOException e) { throw new AssertionError(e); }
    });
    return server;
  }

  static void fanOut() throws Exception {
    var meeting = new CyclicBarrier(2);
    Callable<String> profile = () -> { meeting.await(5, TimeUnit.SECONDS); return "Profile"; };
    Callable<String> activity = () -> { meeting.await(5, TimeUnit.SECONDS); return "Activity"; };
    var pair = RequestScope.fetch(profile, activity, budget());
    check(pair.equals(new RequestScope.Pair("Profile", "Activity")), "both results, each in its slot");

    var server = serve(StructuredServer.routes(() -> "Profile", () -> "Activity", 8, 2000));
    try (server) {
      String response = CacheTest.request(server.port(), "/overview");
      check(response.startsWith("HTTP/1.1 200 ") && response.endsWith("\r\n\r\nProfile | Activity"),
          "/overview over TCP: " + response);
    }
    check(server.awaitTermination(5, TimeUnit.SECONDS), "server tasks did not terminate");
    System.out.println("PASS structured fan-out returns both subtask results");
  }

  static void virtualSubtasks() throws Exception {
    var threads = ConcurrentHashMap.<Thread>newKeySet();
    Callable<String> child = () -> {
      check(Thread.currentThread().isVirtual(), "subtask on a platform thread");
      threads.add(Thread.currentThread());
      return "ok";
    };
    var caller = Thread.currentThread();
    RequestScope.fetch(child, child, budget());
    check(threads.size() == 2, "each subtask has its own thread");
    check(!threads.contains(caller), "subtasks ran on the caller's thread");
    System.out.println("PASS structured subtasks execute on virtual threads");
  }

  static void failFast() throws Exception {
    var children = new Children();
    Callable<String> activity = () -> {
      children.running.incrementAndGet();
      children.started.countDown();
      try {
        check(children.started.await(5, TimeUnit.SECONDS), "sibling never started");
        throw new IllegalStateException("Activity service down");
      } finally { children.running.decrementAndGet(); }
    };
    long start = System.nanoTime();
    try {
      RequestScope.fetch(children.untilInterrupted(), activity, budget());
      throw new AssertionError("failure was not propagated");
    } catch (ExecutionException e) {
      check(e.getCause() instanceof IllegalStateException
          && e.getCause().getMessage().equals("Activity service down"), "cause preserved");
    }
    check(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(4), "failure was not seen promptly");
    check(children.interrupted.get() == 1, "the sibling was not interrupted");
    check(children.running.get() == 0, "a child was still running when fetch returned");

    var gate = new CountDownLatch(1);
    var server = serve(StructuredServer.routes(() -> { gate.await(); return "Profile"; },
        () -> { throw new IllegalStateException("down"); }, 8, 2000));
    try (server) {
      check(CacheTest.request(server.port(), "/overview").startsWith("HTTP/1.1 502 "), "failure maps to 502");
    } finally { gate.countDown(); }
    check(server.awaitTermination(5, TimeUnit.SECONDS), "server tasks did not terminate");
    System.out.println("PASS structured failure cancels the sibling and fails fast");
  }

  static void deadlineAndAdmission() throws Exception {
    var children = new Children();
    long start = System.nanoTime();
    try {
      RequestScope.fetch(children.untilInterrupted(), children.untilInterrupted(),
          Deadline.after(200, TimeUnit.MILLISECONDS));
      throw new AssertionError("deadline was not enforced");
    } catch (TimeoutException expected) { }
    long elapsed = System.nanoTime() - start;
    check(elapsed >= TimeUnit.MILLISECONDS.toNanos(200), "timed out before the budget");
    check(elapsed < TimeUnit.SECONDS.toNanos(4), "deadline did not bound the fan-out");
    check(children.interrupted.get() == 2, "both children interrupted");
    check(children.running.get() == 0, "a child was still running when fetch returned");

    var calls = new AtomicInteger();
    try {
      RequestScope.fetch(() -> "p" + calls.incrementAndGet(), () -> "a" + calls.incrementAndGet(),
          new Deadline(System.nanoTime(), 1));
      throw new AssertionError("expired budget was accepted");
    } catch (TimeoutException expected) { }
    check(calls.get() == 0, "an expired budget still started children");

    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var server = serve(StructuredServer.routes(
        () -> { entered.countDown(); release.await(); return "Profile"; }, () -> "Activity", 1, 3000));
    try (server; var client = Executors.newVirtualThreadPerTaskExecutor()) {
      var first = client.submit(() -> CacheTest.request(server.port(), "/overview"));
      check(entered.await(5, TimeUnit.SECONDS), "first scope never started");
      check(CacheTest.request(server.port(), "/overview").startsWith("HTTP/1.1 503 "),
          "second scope admitted beyond one slot");
      release.countDown();
      check(first.get(5, TimeUnit.SECONDS).endsWith("\r\n\r\nProfile | Activity"), "admitted scope completes");
      check(CacheTest.request(server.port(), "/overview").startsWith("HTTP/1.1 200 "), "slot recovered");
    } finally { release.countDown(); }
    check(server.awaitTermination(5, TimeUnit.SECONDS), "server tasks did not terminate");

    var slow = serve(StructuredServer.routes(() -> { new CountDownLatch(1).await(); return "never"; },
        () -> "Activity", 8, 150));
    try (slow) {
      check(CacheTest.request(slow.port(), "/overview").startsWith("HTTP/1.1 504 "), "timeout maps to 504");
    }
    check(slow.awaitTermination(5, TimeUnit.SECONDS), "server tasks did not terminate");
    System.out.println("PASS structured deadline bounds the whole fan-out");
  }

  public static void main(String[] args) throws Exception {
    fanOut();
    virtualSubtasks();
    failFast();
    deadlineAndAdmission();
  }
}
