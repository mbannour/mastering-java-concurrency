# Chapter 24 — Scoped Values and Context Propagation

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints excerpts of ContextServer; the excerpts below are cut from `source/ContextServer.java` by the line numbers the captions give, and that file was reconstructed around them for this edition (author review required). Context21 and ScopedStable25 are printed in full and live in `source/preview/` (they need their own JDK, Context21 also preview flags, so they are not in `src/`). The scoped-value fragment of section 24.2 is not a complete program. Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter24.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running LostContextLab (book page 332)

```text
javac -d out source/*.java
javac -cp out -d out chapter24/steps/*.java
java -cp out LostContextLab
```

## LostContextLab (book page 332)

```text
$ java -cp out LostContextLab
ThreadLocal, child on its own thread:                    request B's child sees null
InheritableThreadLocal, a new thread per task:           request B's child sees B
InheritableThreadLocal, a pooled worker from request A:  request B's child sees A
passed as an argument, same pooled worker:               request B's child sees B
```

## Listing 24.1 ContextServer.java (lines 6–13 of 47) — excerpt; complete reconstructed file: `source/ContextServer.java` (book page 333)

*context as a value, passed on purpose*

```java
record Context(String requestId) {
  Context { Objects.requireNonNull(requestId); }
  static Context create() { return new Context(UUID.randomUUID().toString()); }
}
@FunctionalInterface interface Child {
  String call(Context context) throws Exception;
}
static Router routes(Child profile, Child activity) {
```

1. Chapter 11: safe to share with any number of children.
2. A child cannot be written without saying that it needs the context.

## Listing 24.2 ContextServer.java (lines 20–28 of 47) — excerpt; complete reconstructed file: `source/ContextServer.java` (book page 334)

*one context per request, given to both children*

```java
var context = Context.create();
try {
  var pair = RequestScope.fetch(
       () -> profile.call(context),
       () -> activity.call(context),
       Deadline.after(750, TimeUnit.MILLISECONDS));
  return HttpResponse.text(200,"OK",context.requestId()
       + " | " + pair.profile() + " | " + pair.activity());
} catch (ExecutionException e) {
```

1. The lambda carries the value across the thread boundary. No thread, pool or scheduler is involved in getting it there.
2. The same object. Chapter 23's scope guarantees both are finished before the handler returns.

## ContextServer (book page 334)

```text
java -cp out ContextServer
```

```text
$ curl -s http://127.0.0.1:8080/context
2f36a89a-faf8-4486-92bb-b3b242d716f2 | profile:2f36a89a-faf8-4486-92bb-b3b242d716f2 | activity:2f36a89a-faf8-4486-92bb-b3b242d716f2
$ curl -s http://127.0.0.1:8080/context
8fa5769a-c7d9-4f60-ab19-08c658dfb195 | profile:8fa5769a-c7d9-4f60-ab19-08c658dfb195 | activity:8fa5769a-c7d9-4f60-ab19-08c658dfb195
(requests: 2, distinct ids: 2)
```

## A scoped-value binding — fragment (book page 335)

```java
private static final ScopedValue<String> ID = ScopedValue.newInstance();

ScopedValue.where(ID, "request-A").run(() -> {
  // ID.get() is "request-A" here, and in every method called from here
});
// here ID is not bound
```

## Context21.java — requires JDK 21 with --enable-preview; file: `source/preview/java21/Context21.java` (book page 337)

```java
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

```text
$ javac --enable-preview --release 21 -d out21 preview/java21/Context21.java
$ java --enable-preview -cp out21 Context21
PASS ScopedValue nesting, exceptional restoration, structured inheritance, ordinary-thread isolation
```

## ScopedStable25.java — requires JDK 25; file: `source/preview/java25/ScopedStable25.java` (book page 338)

```java
public class ScopedStable25 {
  private static final ScopedValue<String> ID = ScopedValue.newInstance();
  public static void main(String[] args) {
    ScopedValue.where(ID,"request-A").run(() -> System.out.println(ID.get()));
    if (ID.isBound()) throw new AssertionError();
  }
}
```

```text
$ $JAVA25_HOME/bin/javac --release 25 -d out25 preview/java25/ScopedStable25.java
$ $JAVA25_HOME/bin/java -cp out25 ScopedStable25
request-A
```
