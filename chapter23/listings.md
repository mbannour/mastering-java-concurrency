# Chapter 23 — Structured Concurrency

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints excerpts of RequestScope and StructuredServer; the excerpts below are cut from `source/RequestScope.java` and `source/StructuredServer.java` by the line numbers the captions give, and those files were reconstructed around them for this edition (author review required). Preview21 and Preview25 are printed in full and live in `source/preview/` (they need preview flags and their own JDK, so they are not in `src/`). Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter23.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running OrphanLab (book page 319)

```text
javac -d out source/*.java
javac -cp out -d out chapter23/steps/*.java
java -cp out OrphanLab
```

## OrphanLab (book page 320)

```text
$ java -cp out OrphanLab
get() in submission order: the failure at 0.01 s reached the parent after 2.0 s
get() on the failing task first: the parent gives up after 0.0 s
  the request is over; its other task is still running: true
  it ran to its end, 2.0 s after the request began, and its result was thrown away
```

## Listing 23.1 RequestScope.java (lines 9–31 of 33) — excerpt; complete reconstructed file: `source/RequestScope.java` (book page 322)

*a block that no child outlives*

```java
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
```

1. Results arrive as they finish, not as they were submitted. This fixes the first half of the experiment.
2. Each result carries its index, so arrival order does not matter.
3. Chapter 7's budget, shared by both waits.
4. If the first task to finish failed, this throws now, and the block is left.
5. However the block is left (success, failure, timeout), every child is interrupted. Cancelling a finished task does nothing.
6. Closing the executor waits until both children have really ended. This line is what makes it structured.

## ScopeLab (book page 324)

```text
java -cp out ScopeLab
```

```text
$ java -cp out ScopeLab
both succeed (80 and 120 ms):  Profile | Activity after 0.1 s; children still running: 0, interrupted: 0
one fails after 10 ms:         failed: Activity service down after 0.0 s; children still running: 0, interrupted: 1
both need 2 s, budget 300 ms:  timed out after 0.3 s; children still running: 0, interrupted: 2
```

## Listing 23.2 StructuredServer.java (lines 9–25 of 36) — excerpt; complete reconstructed file: `source/StructuredServer.java` (book page 325)

*admission around a scope*

```java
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
```

1. Virtual threads are unlimited; this route is not. Eight scopes, so at most sixteen child calls.
2. No callbacks, no `thenCombine`.
3. Each failure mode maps to a status: 504, 502, 503.
4. `fetch` has returned, so no child is still using what the permit protects. Chapter 9 needed a whole class to guarantee this.

## StructuredServer (book page 325)

```text
java -cp out StructuredServer
```

```text
$ curl -s -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/overview
Profile | Activity   (after 0.170403 s)
```

## Preview21.java — requires JDK 21 with --enable-preview; file: `source/preview/java21/Preview21.java` (book page 326)

```java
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

```text
$ javac --enable-preview --release 21 -d out21 preview/java21/Preview21.java
$ java --enable-preview -cp out21 Preview21
Profile | Activity
```

## Preview25.java — requires JDK 25 with --enable-preview; file: `source/preview/java25/Preview25.java` (book page 326)

```java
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

```text
$ $JAVA25_HOME/bin/javac --enable-preview --release 25 -d out25 preview/java25/Preview25.java
$ $JAVA25_HOME/bin/java --enable-preview -cp out25 Preview25
Profile | Activity
```
