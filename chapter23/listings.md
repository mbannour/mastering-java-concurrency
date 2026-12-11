# Chapter 23 — Structured Concurrency

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Listing 23.1 RequestScope.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 285)

```text
import java.util.concurrent.*;
/** Fixed two-child, all-or-fail scope using stable Java 21 APIs. */
final class RequestScope {
  record Pair(String profile, String activity) {}
  private record Result(int index, String value) {}
  static Pair fetch(Callable<String> profile, Callable<String> activity,
      Deadline deadline)
      throws InterruptedException, ExecutionException, TimeoutException {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var done = new ExecutorCompletionService<Result>(executor);
      Future<Result> a = null, b = null;
      try {


              if (deadline.remaining() == 0) throw new TimeoutException();
              a = done.submit(() -> new Result(0, profile.call()));
              b = done.submit(() -> new Result(1, activity.call()));
              String[] values = new String[2];
              for (int i = 0; i < 2; i++) {
                long left = deadline.remaining();
                if (left == 0) throw new TimeoutException();
                var next = done.poll(left, TimeUnit.NANOSECONDS);
                if (next == null) throw new TimeoutException();
                var result = next.get();
                values[result.index()] = result.value();
              }
              if (deadline.remaining() == 0) throw new TimeoutException();
              return new Pair(values[0], values[1]);
            } finally {
              if (a != null) a.cancel(true);
              if (b != null) b.cancel(true);
            }
          } // close waits for actual termination, even after cancellation
      }
  }
```

## Listing 23.2 StructuredServer.java — compiled on JDK 21; no test class in the manuscript exercises it directly (PDF page 286)

```text
  import java.util.concurrent.*;
  /** Isolated request orchestration demo; no preview dependencies. */
  public final class StructuredServer {
    static Router routes(Callable<String> profile, Callable<String> activity,
        int capacity, long timeoutMillis) {
      var slots = new Semaphore(capacity);
      return new Router.Builder()
          .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
          .add("GET", "/overview", r -> {
        if (!slots.tryAcquire())
            return HttpResponse.text(503,"Service Unavailable","Busy");
        try {


          var result = RequestScope.fetch(profile, activity,
              Deadline.after(timeoutMillis, TimeUnit.MILLISECONDS));
          return HttpResponse.text(200,"OK",
              result.profile() + " | " + result.activity());
        } catch (TimeoutException e) {
          return HttpResponse.text(504,"Gateway Timeout","Timed out");
        } catch (ExecutionException e) {
          return HttpResponse.text(502,"Bad Gateway","Dependency failed");
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          return HttpResponse.text(503,"Service Unavailable","Interrupted");
        } finally { slots.release(); }
      }).build();
    }
    public static void main(String[] args) throws Exception {
      int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
      var router = routes(() -> { Thread.sleep(80); return "Profile"; },
          () -> { Thread.sleep(120); return "Activity"; }, 8, 750);
      try (var server = new VirtualServer(port, router, 128)) {
        System.out.println("StructuredServer listening on " + server.port());
        server.run();
      }
    }
}
```

## Listing 23.3 Preview21.java — Java 21 preview API; compiled and run on JDK 21 with --enable-preview (PDF page 287)

```text
import java.time.Instant;
import java.util.concurrent.StructuredTaskScope;
public class Preview21 {
  public static void main(String[] args) throws Exception {
    try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
      var profile = scope.fork(() -> "Profile");
      var activity = scope.fork(() -> "Activity");
      scope.joinUntil(Instant.now().plusSeconds(2)).throwIfFailed();
      System.out.println(profile.get() + " | " + activity.get());
    }
  }
}
```

## Block 4 (PDF page 288)

```text
  javac --enable-preview --release 21 -d out preview/java21/Preview21.java
  java --enable-preview -cp out Preview21
```

## Listing 23.4 Preview25.java — requires JDK 25; not executed for this edition (PDF page 288)

```text
  import java.time.Duration;
  import java.util.concurrent.StructuredTaskScope;
  import java.util.concurrent.StructuredTaskScope.Joiner;
  public class Preview25 {
    public static void main(String[] args) throws Exception {
      try (var scope = StructuredTaskScope.open(
          Joiner.<String>awaitAllSuccessfulOrThrow(),
          config -> config.withTimeout(Duration.ofSeconds(2)))) {
        var profile = scope.fork(() -> "Profile");
        var activity = scope.fork(() -> "Activity");
        scope.join();
        System.out.println(profile.get() + " | " + activity.get());
      }
    }
  }
```

## Block 6 (PDF page 288)

```text
  javac --enable-preview --release 25 -d out25 preview/java25/Preview25.java
  java --enable-preview -cp out25 Preview25
```

## Block 7 (PDF page 288)

```text
  JAVA VERSION NOTE

  This book targets Java 21 and Java 25. Structured concurrency kept changing after Java 25: it previewed
  again in JDK 26 (JEP 525) with minor changes and in JDK 27 (JEP 533), which adds a type parameter
  for the exception thrown by join(). A finalization proposal, JEP 543, is listed by OpenJDK as integrated
  for JDK 28. Until you are on a release where the API is final, keep preview code in separate source sets,
  compile it with the matching --release and --enable-preview, and expect to touch it at every upgrade.
  The stable RequestScope helper in this chapter is unaffected.
```

## Block 8 (PDF page 289)

```text
PASS structured fan-out rendezvous and ordered results
PASS later-submitted child failure cancels sibling and joins cleanup
PASS deadline cancels children and waits for termination
PASS parent interruption cancels both children and joins cleanup
PASS TCP structured overload, failure and readmission
```

## Block 9 (PDF page 289)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build StructuredServer 8080
```
