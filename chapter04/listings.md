# Chapter 4 — Routing, Resource Ownership and Server Lifecycle

Every listing of this edition's chapter, in book order, with its caption and book page, followed by the commands and recorded output the chapter prints. Code is shown without the numbered tags of the printed book. Where a listing matches its file in this repository (ignoring layout), the file's lines are shown and the source location is given; the checker that produced this file reports any listing that differs. Transcripts here are the book's; this repository's own recordings are in `steps/transcripts/`.

Commands and output (book page 82):

```text
javac -d out chapter04/steps/*.java
```

## Listing 4.1 Step1Table.java (lines 24–40 of 109): routes as data — deliberately broken; step program written for this edition; compiled and recorded by scripts/record-chapter04.sh (book page 83)

Source: `chapter04/steps/Step1Table.java`, lines 24–40.

```java
/** path -> method -> handler */
static final Map<String, Map<String, Handler>> ROUTES = new HashMap<>();

static void route(String method, String path, Handler handler) {
  ROUTES.computeIfAbsent(path, p -> new HashMap<>()).put(method, handler);
}

static {
  route("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"));
  route("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"));
  route("GET", "/version", r -> HttpResponse.text(200, "OK", "0.4"));
  route("POST", "/echo", r -> new HttpResponse(200, "OK", r.body(),
      "application/octet-stream", ""));
  route("GET", "/fail", r -> {
    throw new IllegalStateException("a bug in this handler");
  });
}
```

## Listing 4.2 Step1Table.java (lines 42–54 of 109): dispatch is a lookup — step program written for this edition; compiled and recorded by scripts/record-chapter04.sh (book page 84)

Source: `chapter04/steps/Step1Table.java`, lines 42–54.

```java
static HttpResponse dispatch(HttpRequest request) {
  Map<String, Handler> methods = ROUTES.get(request.target());
  if (methods == null) return HttpResponse.text(404, "Not Found", "Not found");
  Handler handler = methods.get(request.method());
  if (handler == null && request.method().equals("HEAD")) {
    handler = methods.get("GET");
  }
  if (handler != null) return handler.handle(request);
  var allowed = new TreeSet<>(methods.keySet());
  if (allowed.contains("GET")) allowed.add("HEAD");
  return new HttpResponse(405, "Method Not Allowed", new byte[0],
      "text/plain", String.join(", ", allowed));
}
```

Commands and output (book page 84):

```text
java -cp out Step1Table
```

Commands and output (book page 85):

```text
$ curl -sS -w '\n' http://127.0.0.1:8080/version
0.4
$ curl -sS -i -X POST http://127.0.0.1:8080/version | grep -E '^(HTTP|Allow)'
HTTP/1.1 405 Method Not Allowed
Allow: GET, HEAD
```

Commands and output (book page 85):

```text
$ curl -sS http://127.0.0.1:8080/fail
curl: (52) Empty reply from server
$ curl -sS http://127.0.0.1:8080/health
curl: (7) Failed to connect to 127.0.0.1 port 8080 after 0 ms: Couldn't connect to server

Step 1 listening on localhost/127.0.0.1:8080
Exception in thread "main" java.lang.IllegalStateException: a bug in this handler
```

Commands and output (book page 86):

```text
java -cp out FreezeLab
```

Commands and output (book page 86):

```text
$ java -cp out FreezeLab
same map:       GET /b -> 200   POST /a -> 200
outer copy:     GET /b -> 404   POST /a -> 200
Router.build(): GET /b -> 404   POST /a -> 405
registering GET /a twice: Duplicate route
```

## Listing 4.3 Router.java (lines 6–24 of 44): configure with a builder, then freeze — snapshot for this chapter; the final version (source/Router.java, Appendix G) adds Builder.metrics() (book page 87)

Source: `chapter04/steps/Router.java`, lines 6–24.

```java
private final Map<String, Map<String, Handler>> routes;
private Router(Map<String, Map<String, Handler>> source) {
  var copy = new HashMap<String, Map<String, Handler>>();
  source.forEach((path, methods) -> copy.put(path, Map.copyOf(methods)));
  routes = Map.copyOf(copy);
}
static final class Builder {
  private final Map<String, Map<String, Handler>> routes = new HashMap<>();
  Builder add(String method, String path, Handler handler) {
    Objects.requireNonNull(handler);
    if (!HttpParser.token(method) || !path.matches("/[A-Za-z0-9/_-]*"))
      throw new IllegalArgumentException("Invalid route");
    if (routes.computeIfAbsent(path, k -> new HashMap<>())
        .putIfAbsent(method, handler) != null)
      throw new IllegalArgumentException("Duplicate route");
    return this;
  }
  Router build() { return new Router(routes); }
}
```

## Listing 4.4 Step2Boundary.java (lines 61–72 of 87): a boundary around application code — step program written for this edition; compiled and recorded by scripts/record-chapter04.sh (book page 88)

Source: `chapter04/steps/Step2Boundary.java`, lines 61–72.

```java
boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS;
boolean head = request.method().equals("HEAD");
HttpResponse response;
try {
  response = router.dispatch(request);
} catch (RuntimeException e) {
  System.out.println("Handler failed: " + e);
  HttpResponse.text(500, "Internal Server Error", "").write(out, false, head);
  return;
}
response.write(out, keep, head);
if (!keep) return;
```

Commands and output (book page 88):

```text
java -cp out Step2Boundary
```

Commands and output (book page 89):

```text
$ curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/fail
500
$ curl -sS -w '\n' http://127.0.0.1:8080/health
UP
```

## Listing 4.5 Step3NaiveClose.java (lines 18–40 of 96): the obvious way to stop — deliberately broken; step program written for this edition; compiled and recorded by scripts/record-chapter04.sh (book page 90)

Source: `chapter04/steps/Step3NaiveClose.java`, lines 18–40.

```java
static final class NaiveServer implements AutoCloseable {
  private final ServerSocket listener;

  NaiveServer() throws IOException {
    listener = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
  }

  int port() {
    return listener.getLocalPort();
  }

  void run() throws IOException {
    while (true) {
      try (Socket client = listener.accept()) {
        LoomServer.handle(client);
      }
    }
  }

  @Override public void close() throws IOException {
    listener.close();
  }
}
```

Commands and output (book page 90):

```text
java -cp out Step3NaiveClose
```

Commands and output (book page 90):

```text
$ java -cp out Step3NaiveClose
Idle server, then close():
   run() threw SocketException: Socket closed
One silent client connected, then close():
   the client sees nothing: the connection is still open
   run() 400 ms after close(): still running
   run() eventually threw SocketException: Socket is closed
```

## Listing 4.6 ManagedServer.java (lines 3–38 of 47): one guard for three facts — compiled on JDK 21; identical to source/ManagedServer.java; exercised by ServerTest and LifecycleTest (book page 91)

Source: `chapter04/steps/ManagedServer.java`, lines 3–38.

```java
final class ManagedServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final Object guard = new Object();
  private Socket active;
  private boolean started, closed;
  ManagedServer(int port, Router router) throws IOException {
    this.router = java.util.Objects.requireNonNull(router);
    listener = new ServerSocket(port,50,InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
  void run() throws IOException {
    synchronized (guard) {
      if (started || closed) throw new IllegalStateException();
      started = true;
    }
    try {
      while (true) {
        Socket socket;
        try { socket = listener.accept(); }
        catch (SocketException e) {
          synchronized (guard) { if (closed) return; }
          throw e;
        }
        try (socket) {
          synchronized (guard) {
            if (closed) return;
            active = socket;
          }
          try { LoomServer.handle(socket, router); }
          catch (IOException e) { /* isolate connection failure */ }
          finally { synchronized (guard) { active = null; } }
        }
      }
    } finally { close(); }
  }
```

## Listing 4.7 ManagedServer.java (lines 39–46 of 47): closing from another thread — compiled on JDK 21; identical to source/ManagedServer.java; exercised by ServerTest and LifecycleTest (book page 93)

Source: `chapter04/steps/ManagedServer.java`, lines 39–46.

```java
@Override public void close() throws IOException {
  synchronized (guard) {
    if (closed) return;
    closed = true;
    try { listener.close(); }
    finally { if (active != null) active.close(); }
  }
}
```

Commands and output (book page 93):

```text
java -cp out LifecycleLab
```

Commands and output (book page 93):

```text
$ java -cp out LifecycleLab
Idle server, then close():
   run() returned normally
One silent client connected, then close() twice:
   the client sees end of stream
   run() returned normally
   run() a second time: IllegalStateException
A handler is waiting (entered: true), then close():
   the client sees end of stream
   run() 300 ms later: still running
   run() once the handler is released: returned normally
```

## Listing 4.8 LoomServer.java (lines 52–58 of 59): version 0.4: main owns the server — snapshot for this chapter; the final version is source/LoomServer.java (Appendix G) (book page 95)

Source: `chapter04/steps/LoomServer.java`, lines 52–58.

```java
public static void main(String[] args) throws IOException {
  int port=args.length==0?8080:Integer.parseInt(args[0]);
  try (var server = new ManagedServer(port, ROUTER)) {
    System.out.println("LoomServer listening on port " + server.port());
    server.run();
  }
}
```

Commands and output (book page 95):

```text
java -cp out LoomServer
```

Commands and output (book page 95):

```text
$ curl -sS -w '\n' http://127.0.0.1:8080/hello
Hello World
$ curl -sS -o /dev/null -w '%{http_code}\n' -X POST http://127.0.0.1:8080/hello
405
$ curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/nowhere
404
```
