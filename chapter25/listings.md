# Chapter 25 — Building a Production-Oriented Virtual-Thread Web Container

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The manuscript calls the container WebContainer and prints four excerpts of it; its full source was not supplied. `source/StepContainer.java` was written around those excerpts for this edition and reuses the book's existing components for everything else (author review required); the excerpts below are cut from it by the line numbers the captions give. Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter25.sh` produces this machine's in `steps/transcripts/`.

## Listing 25.1 StepContainer.java (lines 29–50 of 183) — excerpt; complete reconstructed file: `source/StepContainer.java` (book page 345)

*a chain of filters is a nest of calls*

```java
interface Endpoint {
  HttpResponse handle(HttpRequest r, Context c);
}
interface Filter {
  HttpResponse handle(HttpRequest r, Context c, Endpoint next);
}
interface Child {
  String call(Context c) throws Exception;
}
record Context(String id, LiveConfig.Snapshot config,
    Deadline deadline) {}

static Endpoint pipeline(Endpoint terminal, List<Filter> filters) {
  Endpoint result = terminal;
  for (Filter f : List.copyOf(filters).reversed()) {
    Endpoint next = result;
    result = (r,c) -> f.handle(r,c,next);
  }
  return result;
}

final LiveConfig config = LiveConfig.defaults();
```

1. An endpoint turns a request and its context into a response.
2. A filter gets the same, plus the rest of the chain. It may call `next`, change what comes back, or not call it at all.
3. The last filter wraps the endpoint, the one before wraps that. The copy freezes the chain: Chapter 11.
4. Each layer is itself an endpoint, so layers compose.

## Compiling and running FilterLab (book page 346)

```text
javac -d out source/*.java
javac -cp out -d out chapter25/steps/*.java
java -cp out FilterLab
```

## FilterLab (book page 346)

```text
$ java -cp out FilterLab
filters A, B around the endpoint:
   A enters
   B enters
   endpoint runs
   B exits
   A exits
   -> status 200
filter B answers without calling next:
   A enters
   B refuses
   A exits
   -> status 403
```

## Listing 25.2 StepContainer.java (lines 82–89 of 183) — excerpt; complete reconstructed file: `source/StepContainer.java` (book page 347)

*captured once, at the door*

```java
private HttpResponse application(Endpoint endpoint, HttpRequest request) {
  Deadline deadline = request.deadline() == null
      ? Deadline.after(750, TimeUnit.MILLISECONDS) : request.deadline();
  var context = new Context(UUID.randomUUID().toString(), config.snapshot(), deadline);
  return telemetry.track(r -> endpoint.handle(r, context), request);
}

private HttpResponse overview(Context c, Child profile, Child activity) {
```

1. A request ID (18), one configuration snapshot for the whole request (11), the connection's deadline (7). Immutable, and passed explicitly (24).
2. Chapter 18's wrapper around the whole filter chain: a refusal by a filter is a recorded dispatch.

## Listing 25.3 StepContainer.java (lines 89–108 of 183) — excerpt; complete reconstructed file: `source/StepContainer.java` (book page 347)

*the overview route*

```java
private HttpResponse overview(Context c, Child profile, Child activity) {
  if (!scopes.tryAcquire())
      return HttpResponse.text(503,"Service Unavailable","Busy");
  try {
    var pair = RequestScope.fetch(
        () -> profile.call(c),
        () -> activity.call(c), c.deadline());
    return HttpResponse.text(200,"OK",c.id()+" | "
        +pair.profile()+" | "+pair.activity());
  } catch (ExecutionException e) {
    return HttpResponse.text(502, "Bad Gateway", "Dependency failed");
  } catch (TimeoutException e) {
    return HttpResponse.text(504, "Gateway Timeout", "Timed out");
  } catch (InterruptedException e) {
    Thread.currentThread().interrupt();
    return HttpResponse.text(503, "Service Unavailable", "Interrupted");
  } finally { scopes.release(); }
}

int port() { return listener.getLocalPort(); }
```

1. Eight overview requests at a time, so at most sixteen child calls, however many virtual threads exist.
2. Two children that cannot outlive this method, each given the context.
3. Released only after both children are gone.

## ContainerLab (book page 348)

```text
java -cp out ContainerLab
```

```text
$ java -cp out ContainerLab
VirtualServer.close() with a request in progress:   the client got no reply
container draining, a new connection:               no reply
shutdownGracefully(2 s) with a request in progress: returned true after 0.6 s; the client got 200 OK
configuration version 1:  /overview 200 OK, /health 200 OK "UP"
version 2 (maintenance):  /overview 503 Service Unavailable "Maintenance", /health 200 OK "UP"
application dispatches recorded: 4, failed: 1
```

## Listing 25.4 StepContainer.java (lines 142–160 of 183) — excerpt; complete reconstructed file: `source/StepContainer.java` (book page 349)

*stop admitting, wait, then insist*

```java
void beginDrain() throws IOException {
  synchronized (guard) {
    if (stopping) return;
    stopping = true;
    telemetry.ready(false);
    try { listener.close(); }
    finally { tasks.shutdown(); }
  }
}
boolean shutdownGracefully(long graceMs, long forceMs)
    throws IOException, InterruptedException {
  beginDrain();
  if (tasks.awaitTermination(graceMs, TimeUnit.MILLISECONDS))
      return true;
  close();
  return tasks.awaitTermination(forceMs, TimeUnit.MILLISECONDS);
}

@Override public void close() throws IOException {
```

1. Readiness goes false, so a load balancer stops sending work (Chapter 18).
2. No new connections.
3. `shutdown`, not `shutdownNow`: running tasks are left alone.
4. Wait for the admitted work to finish.
5. Only if the grace period ran out: close the sockets and interrupt.
6. `false` means something is still running. Chapter 7's two-phase shutdown, on virtual threads.

## StepContainer, the whole thing (book page 350)

```text
java -cp out StepContainer
```

```text
$ curl -s http://127.0.0.1:8080/health
UP
$ curl -s http://127.0.0.1:8080/overview
5a52fa56-5afa-4eae-8d6b-ba1948e9223d | profile:5a52fa56-5afa-4eae-8d6b-ba1948e9223d | activity:5a52fa56-5afa-4eae-8d6b-ba1948e9223d
$ curl -s http://127.0.0.1:8080/ready
READY
$ curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/nothing
404
$ curl -s http://127.0.0.1:8080/metrics
started=5
active=1
completed=4
failed=0
observations=5
```
