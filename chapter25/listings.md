# Chapter 25 — Building a Production-Oriented Virtual-Thread Web Container

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 305)

```text
PREDICT

With A and B wrapping the endpoint, which order is observed? A enters, B enters, endpoint runs, B
exits, A exits. The test verifies this precise sequence. The defensive list copy freezes the chain structure,
not the internal state of filters. The contract assumes a filter invokes next at most once unless an explicit
retry policy has been designed.

interface Endpoint {
  HttpResponse handle(HttpRequest r, Context c);
}
interface Filter {
  HttpResponse handle(HttpRequest r, Context c, Endpoint next);
}
static Endpoint pipeline(Endpoint terminal, List<Filter> filters) {
  Endpoint result = terminal;
  for (Filter f : List.copyOf(filters).reversed()) {
    Endpoint next = result;
    result = (r,c) -> f.handle(r,c,next);
  }
  return result;
}
```

## Block 2 (PDF page 306)

```text
record Context(String id, LiveConfig.Snapshot config,
    Deadline deadline) {}
```

## Block 3 (PDF page 306)

```text
if (!scopes.tryAcquire())
    return HttpResponse.text(503,"Service Unavailable","Busy");
try {
  var pair = RequestScope.fetch(
      () -> "profile:" + c.id(),
      () -> "activity:" + c.id(), c.deadline());
  return HttpResponse.text(200,"OK",c.id()+" | "
      +pair.profile()+" | "+pair.activity());
} finally { scopes.release(); }
```

## Block 4 (PDF page 306)

```text
void beginDrain() throws IOException {
  synchronized (guard) {
    if (stopping) return;
    stopping = true;
    telemetry.ready(false);
    try { listener.close(); }
    finally { tasks.shutdown(); }
  }



                                  beginDrain()                          grace expires: close()

        Admission         accepting                                     listener closed

         Admitted                   handler finishes its response
       connection

Stuck connection                                      still running                       forced

      Coordinator                                       await (grace)                     await (force)



                                                                                                          time →
```

## Block 5 (PDF page 307)

```text
}
boolean shutdownGracefully(long graceMs, long forceMs)
    throws IOException, InterruptedException {
  beginDrain();
  if (tasks.awaitTermination(graceMs, TimeUnit.MILLISECONDS))
      return true;
  close();
  return tasks.awaitTermination(forceMs, TimeUnit.MILLISECONDS);
}
```

## Block 6 (PDF page 308)

```text
  PASS container middleware nesting
  PASS container TCP context, maintenance, readiness and telemetry
  PASS container graceful drain preserves admitted response
```

## Block 7 (PDF page 308)

```text
  bash run-tests.sh
  mkdir -p build
  javac --release 21 -Xlint:all -d build src/*.java
  java -cp build WebContainer 8080 128
```

## Block 8 (PDF page 308)

```text
  curl -i http://localhost:8080/health
  curl -i http://localhost:8080/ready
  curl -i http://localhost:8080/overview
  curl -i http://localhost:8080/metrics
```
