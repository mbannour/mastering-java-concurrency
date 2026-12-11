# Chapter 24 — Scoped Values and Context Propagation

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   static final ThreadLocal<String> USER = new ThreadLocal<>();

   void handle(Request r) {
       USER.set(r.user());
       process();                      // logs, downstream calls, all read USER.get()
   }
```

## Block 2 (PDF page 294)

```text
  var local = new ThreadLocal<String>();
  local.set("request-A");
  try {
    handle();
  } finally {
    local.remove();
  }
```

## Block 3 (PDF page 295)

```text
private static final ScopedValue<String> ID = ScopedValue.newInstance();
// Inside a method:
ScopedValue.where(ID, "request-A").run(() -> {
  System.out.println(ID.get());
});
```

## Listing 24.1 Context21.java — Java 21 preview API; compiled and run on JDK 21 with --enable-preview (PDF page 297)

```text
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.FutureTask;
public class Context21 {
  private static final ScopedValue<String> ID = ScopedValue.newInstance();
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  public static void main(String[] args) throws Exception {
    check(!ID.isBound());
    ScopedValue.where(ID,"outer").call(() -> {
      check(ID.get().equals("outer"));
      try {
        ScopedValue.where(ID,"inner").run(() -> {
          check(ID.get().equals("inner"));
          throw new IllegalStateException("injected");
        });
      } catch (IllegalStateException expected) { check(ID.get().equals("outer")); }
      try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
        var a = scope.fork(ID::get); var b = scope.fork(ID::get);
        scope.join().throwIfFailed();
        check(a.get().equals("outer") && b.get().equals("outer"));
      }
      var ordinary = new FutureTask<Boolean>(ID::isBound);
      Thread.ofVirtual().start(ordinary);
      check(!ordinary.get());
      return null;
    });
    check(!ID.isBound());


        System.out.println("PASS ScopedValue nesting, exceptional restoration, structured inheritance, ordinary-thread isolation");
    }
}
```

## Block 5 (PDF page 298)

```text
mkdir -p out21
javac --enable-preview --release 21 -d out21 preview/java21/Context21.java
java --enable-preview -cp out21 Context21
```

## Listing 24.2 ScopedStable25.java — requires JDK 25; not executed for this edition (PDF page 298)

```text
public class ScopedStable25 {
  private static final ScopedValue<String> ID = ScopedValue.newInstance();
  public static void main(String[] args) {
    ScopedValue.where(ID,"request-A").run(() -> System.out.println(ID.get()));
    if (ID.isBound()) throw new AssertionError();
  }
}
javac --release 25 -d out25 preview/java25/ScopedStable25.java
    java -cp out25 ScopedStable25
```

## Block 7 (PDF page 298)

```text
try (var scope = StructuredTaskScope.open()) {
  var a = scope.fork(ID::get);
  var b = scope.fork(ID::get);
  scope.join();
  // Both results share the captured binding.
}
```

## Listing 24.3 ContextServer.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 299)

```text
import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.*;
/** Stable Java 21: explicit immutable context across task boundaries. */
public final class ContextServer {
  record Context(String requestId) {
    Context { Objects.requireNonNull(requestId); }
    static Context create() { return new Context(UUID.randomUUID().toString()); }
  }
  @FunctionalInterface interface Child {
    String call(Context context) throws Exception;
  }
  static Router routes(Child profile, Child activity) {
    var slots = new Semaphore(8);
    return new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
        .add("GET", "/context", r -> {
      if (!slots.tryAcquire())
          return HttpResponse.text(503,"Service Unavailable","Busy");
      var context = Context.create();
      try {
        var pair = RequestScope.fetch(
            () -> profile.call(context),
            () -> activity.call(context),
            Deadline.after(750, TimeUnit.MILLISECONDS));
        return HttpResponse.text(200,"OK",context.requestId()
            + " | " + pair.profile() + " | " + pair.activity());
      } catch (ExecutionException e) {
        return HttpResponse.text(502,"Bad Gateway","Dependency failed");
      } catch (TimeoutException e) {
        return HttpResponse.text(504,"Gateway Timeout","Timed out");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return HttpResponse.text(503,"Service Unavailable","Interrupted");
      } finally { slots.release(); }
    }).build();
  }
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    try (var server = new VirtualServer(port,
        routes(c -> "profile:" + c.requestId(),
        c -> "activity:" + c.requestId()), 128)) {
      System.out.println("ContextServer listening on " + server.port());
      server.run();


        }
    }
}
```

## Block 9 (PDF page 300)

```text
PASS pooled ThreadLocal leak reproduced and removed
PASS inheritable context creation snapshot and opt-out
PASS TCP concurrent request correlation and isolation
PASS TCP context failure and subsequent recovery
PASS ScopedValue nesting, exceptional restoration, structured inheritance, ordinary-thread isolation
```

## Block 10 (PDF page 300)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build ContextServer 8080
```
