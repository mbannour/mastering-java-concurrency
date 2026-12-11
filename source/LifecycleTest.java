// Reconstructed for this edition from Chapter 4; not printed in full in the book. Author review required.
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.*;
public class LifecycleTest {
  static void check(boolean b, String m) { if (!b) throw new AssertionError(m); }
  static HttpRequest req(String method, String path) {
    return new HttpRequest(method, path, Map.of(), new byte[0], false);
  }
  static FutureTask<Void> start(ManagedServer s) {
    var t = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(t);
    return t;
  }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    var b = new Router.Builder().add("GET", "/a", r -> HttpResponse.text(200, "OK", "a"));
    var router = b.build();
    b.add("GET", "/b", r -> HttpResponse.text(200, "OK", "b"));
    check(router.dispatch(req("GET", "/b")).status() == 404, "snapshot");
    check(router.dispatch(req("HEAD", "/a")).status() == 200, "HEAD fallback");
    check(router.dispatch(req("POST", "/a")).allow().equals("GET, HEAD"), "Allow");
    try {
      b.add("GET", "/a", r -> null);
      throw new AssertionError("duplicate");
    } catch (IllegalArgumentException expected) {
      check(expected.getMessage().equals("Duplicate route"), "duplicate message");
    }
    System.out.println("PASS route snapshot, HEAD fallback, Allow and duplicate registration");

    var custom = new Router.Builder()
        .add("GET", "/fail", r -> { throw new IllegalStateException(); })
        .add("GET", "/ok", r -> HttpResponse.text(200, "OK", "ok")).build();
    try (var s = new ManagedServer(0, custom)) {
      var task = start(s);
      int p = s.port();
      ServerTest.status(p, "GET /fail HTTP/1.1\r\nHost: x\r\n\r\n", 500);
      ServerTest.status(p, "GET /ok HTTP/1.1\r\nHost: x\r\n\r\n", 200);
      s.close();
      s.close();
      task.get(5, TimeUnit.SECONDS);
    }
    System.out.println("PASS handler failure isolation and idempotent close");

    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var gate = new Router.Builder().add("GET", "/gate", r -> {
      entered.countDown();
      try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
      return HttpResponse.text(200, "OK", "gate");
    }).build();
    try (var s = new ManagedServer(0, gate); Socket client = ServerTest.connect(s.port())) {
      var task = start(s);
      try {
        client.getOutputStream().write("GET /gate HTTP/1.1\r\nHost: x\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        check(entered.await(5, TimeUnit.SECONDS), "handler entered");
        s.close();
        check(client.getInputStream().read() == -1, "active socket closed");
        check(!task.isDone(), "close is not handler cancellation");
      } finally {
        release.countDown();
      }
      task.get(5, TimeUnit.SECONDS);
    }
    System.out.println("PASS active socket closure; running handler requires cooperation");
  }
}
