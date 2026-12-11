// Written for this edition from Chapter 24: it exercises RequestContext and ContextServer. Author review required.
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public final class ContextTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static LiveConfig.Snapshot config(long version) {
    return new LiveConfig.Snapshot(version, "request-" + version, false, Set.of());
  }

  static void bindingAndClearing() throws Exception {
    check(RequestContext.current() == null, "unbound before");
    var a = config(1);
    var seen = RequestContext.within(a, RequestContext::current);
    check(seen == a, "binding visible inside");
    check(RequestContext.current() == null, "binding cleared after");
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var onVirtual = executor.submit(() -> {
        var inside = RequestContext.within(config(2), () -> RequestContext.current().version());
        return inside == 2 && RequestContext.current() == null;
      });
      check(onVirtual.get(5, TimeUnit.SECONDS), "binding and clearing on a virtual thread");
    }
    System.out.println("PASS context binding is visible inside and cleared after");
  }

  static void nestedRestoration() {
    var outer = config(1);
    var inner = config(2);
    RequestContext.within(outer, () -> {
      check(RequestContext.current() == outer, "outer binding");
      RequestContext.within(inner, () -> {
        check(RequestContext.current() == inner, "inner binding shadows the outer one");
        return null;
      });
      check(RequestContext.current() == outer, "outer binding restored");
      return null;
    });
    check(RequestContext.current() == null, "nothing bound after the outer block");
    System.out.println("PASS nested bindings restore the enclosing value");
  }

  static void exceptionalRestoration() {
    var outer = config(1);
    try {
      RequestContext.within(outer, () -> {
        try {
          RequestContext.within(config(2), () -> { throw new IllegalStateException("injected"); });
          throw new AssertionError("inner exception swallowed");
        } catch (IllegalStateException expected) {
          check(RequestContext.current() == outer, "outer restored after the inner block threw");
        }
        throw new IllegalArgumentException("outer injected");
      });
      throw new AssertionError("outer exception swallowed");
    } catch (IllegalArgumentException expected) {
      check(RequestContext.current() == null, "binding cleared after the outer block threw");
    }
    System.out.println("PASS context is restored on exceptional unwinding");
  }

  static void pooledWorker() throws Exception {
    var raw = new ThreadLocal<String>();
    var inheritable = new InheritableThreadLocal<String>();
    var firstWorker = new AtomicReference<Thread>();
    try (var pool = Executors.newSingleThreadExecutor()) {
      inheritable.set("A");
      pool.submit(() -> {
        firstWorker.set(Thread.currentThread());
        raw.set("A");
        RequestContext.within(config(1), () -> null);
      }).get(5, TimeUnit.SECONDS);
      inheritable.set("B");
      var context = new ContextServer.Context("B");
      var second = pool.submit(() -> {
        check(Thread.currentThread() == firstWorker.get(), "the pool reused its worker");
        check("A".equals(raw.get()), "control: a ThreadLocal set without remove leaks to the next task");
        check("A".equals(inheritable.get()), "control: the worker kept the value inherited at creation");
        check(RequestContext.current() == null, "RequestContext leaked to the next task");
        check(context.requestId().equals("B"), "explicitly captured context");
        return true;
      });
      check(second.get(5, TimeUnit.SECONDS), "second task");
    } finally { inheritable.remove(); }

    var server = new VirtualServer(0, ContextServer.routes(c -> "profile:" + c.requestId(),
        c -> "activity:" + c.requestId()), 16);
    Thread.ofPlatform().daemon().name("context-accept").start(() -> {
      try { server.run(); } catch (IOException e) { throw new AssertionError(e); }
    });
    try (server) {
      String first = body(CacheTest.request(server.port(), "/context"));
      String second = body(CacheTest.request(server.port(), "/context"));
      check(consistent(first) && consistent(second), "both children see their own request's id");
      check(!first.equals(second), "the second request saw the first request's id");
    }
    check(server.awaitTermination(5, TimeUnit.SECONDS), "server tasks did not terminate");
    System.out.println("PASS context does not leak onto a reused pooled thread");
  }

  static String body(String response) {
    check(response.startsWith("HTTP/1.1 200 "), "status: " + response);
    return response.substring(response.indexOf("\r\n\r\n") + 4);
  }

  static boolean consistent(String body) {
    String[] parts = body.split(" \\| ");
    return parts.length == 3 && parts[0].length() == 36
        && parts[1].equals("profile:" + parts[0]) && parts[2].equals("activity:" + parts[0]);
  }

  public static void main(String[] args) throws Exception {
    bindingAndClearing();
    nestedRestoration();
    exceptionalRestoration();
    pooledWorker();
  }
}
