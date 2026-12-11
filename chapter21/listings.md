# Chapter 21 — Asynchronous I/O, Backpressure and Networking Design Trade-offs

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Listing 21.1 AioServer.java — compiled on JDK 21; exercised by AioTest (PDF page 260)

```text
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Completion-based, bounded, one-request GET/HEAD teaching server. */
public final class AioServer implements AutoCloseable {
  private final AsynchronousChannelGroup group;
  private final AsynchronousServerSocketChannel listener;
  private final int capacity;
  private final long budget;
  private final Object guard = new Object();
  private final Set<Connection> active = new HashSet<>();
  private boolean started, stopping;
  private long rejected;
  AioServer(int port, int threads, int capacity, long millis)
      throws IOException {
    if (threads <= 0 || capacity <= 0 || millis <= 0)
        throw new IllegalArgumentException();
    this.capacity = capacity;
    budget = TimeUnit.MILLISECONDS.toNanos(millis);
    group = AsynchronousChannelGroup.withFixedThreadPool(threads,
        Thread.ofPlatform().name("aio-", 0)
        .inheritInheritableThreadLocals(false).factory());
    try {
      listener = AsynchronousServerSocketChannel.open(group);
      listener.bind(new InetSocketAddress(
          InetAddress.getLoopbackAddress(), port), 50);
    } catch (IOException | RuntimeException e) {
      group.shutdownNow();
      throw e;
    }
  }
  int port() throws IOException {
    return ((InetSocketAddress) listener.getLocalAddress()).getPort();
  }
  int active() { synchronized (guard) { return active.size(); } }
  long rejected() { synchronized (guard) { return rejected; } }
  void start() {
    synchronized (guard) {
      if (started || stopping) throw new IllegalStateException();
      started = true;
    }
    acceptNext();
  }
  private void acceptNext() {
```

## Block 2 (PDF page 261)

```text
 acceptHandler = new CompletionHandler<>() {
```

## Block 3 (PDF page 261)

```text
 Connection c = null;
 synchronized (guard) {
   if (!stopping && active.size() < capacity) {
     c = new Connection(ch);
     active.add(c);
   } else if (!stopping) rejected++;
 }
 // Re-arm only after admission; no unbounded accepted backlog in user code.
 if (c == null) closeChannel(ch);
 else c.readNext();
 acceptNext();
```

## Block 4 (PDF page 261)

```text
 stopAfterFailure();
```

## Block 5 (PDF page 261)

```text
 if (!finished.compareAndSet(false, true)) return;
 closeChannel(ch);
 synchronized (guard) { active.remove(this); }
```

## Block 6 (PDF page 261)

```text
 long left = remaining();
 if (finished.get() || left == 0) { finish(); return; }
 try { ch.read(input, left, TimeUnit.NANOSECONDS, this, readHandler); }
 catch (RuntimeException e) { finish(); }
 // No access to input here: completion may already be running.
```

## Block 7 (PDF page 262)

```text
    void writeNext() {
      long left = remaining();
      if (finished.get() || left == 0) { finish(); return; }
      if (!output.hasRemaining()) { finish(); return; }
      try { ch.write(output, left, TimeUnit.NANOSECONDS, this, writeHandler); }
      catch (RuntimeException e) { finish(); }
    }
    void onRead(int n) throws IOException {
      if (finished.get() || n < 0 || remaining() == 0) { finish(); return; }
      while (scanned < input.position()) {
        tail = (tail << 8) | (input.get(scanned++) & 255);
        if (tail == 0x0d0a0d0a) {
           prepare(Arrays.copyOf(input.array(), scanned));
           writeNext();
           return;
        }
      }
      if (!input.hasRemaining()) finish();
      else readNext();
    }
    void prepare(byte[] header) throws IOException {
      var stream = new ByteArrayInputStream(header);
      HttpResponse response; boolean head = false;
      try {
        var r = HttpParser.read(new FrameReader((b,left)->stream.read(b),4096));
        head = r.method().equals("HEAD");
        if (!(head || r.method().equals("GET")))
             response = new HttpResponse(405,"Method Not Allowed",
             new byte[0],"text/plain","GET, HEAD");
        else response = switch (r.target()) {
           case "/health" -> HttpResponse.text(200,"OK","UP");
           case "/hello" -> HttpResponse.text(200,"OK","Hello World");
           default -> HttpResponse.text(404,"Not Found","Not found");
        };
      } catch (IOException invalid) {
        response = HttpResponse.text(400,"Bad Request","");
      }
      var bytes = new ByteArrayOutputStream();
      response.write(bytes,false,head);
      output = ByteBuffer.wrap(bytes.toByteArray());
    }
  }
  private final CompletionHandler<Integer, Connection> readHandler =
       new CompletionHandler<>() {
     public void completed(Integer n, Connection c) {
       try { c.onRead(n); }
       catch (IOException | RuntimeException e) { c.finish(); }
     }
     public void failed(Throwable failure, Connection c) { c.finish(); }
  };


   private final CompletionHandler<Integer, Connection> writeHandler =
        new CompletionHandler<>() {
      public void completed(Integer n, Connection c) {
        if (n < 0) c.finish();
        else c.writeNext();
      }
      public void failed(Throwable failure, Connection c) { c.finish(); }
   };
   @Override public void close() throws IOException {
      synchronized (guard) { stopping = true; }
      // Group closes all channels. Pending handlers still retire their state.
      group.shutdownNow();
   }
   boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
      return group.awaitTermination(time,unit);
   }
   public static void main(String[] args) throws Exception {
      try (var s = new AioServer(args.length==0?8080:Integer.parseInt(args[0]),2,128,5000)) {
        System.out.println("AIO loopback port " + s.port());
        s.start();
        while (!s.awaitTermination(1,TimeUnit.DAYS)) { }
      }
   }
```

## Block 8 (PDF page 264)

```text
PASS AIO fragmented header, independent progress, HEAD and invalid request
PASS AIO capacity refusal, EOF retirement and readmission
PASS AIO incomplete request timeout and recovery
PASS AIO shutdown closes pending reads and terminates group
```

## Listing 21.2 AioTest.java — compiled and run on JDK 21: all groups pass (PDF page 264)

```text
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
final class AioTest {
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  static void until(BooleanSupplier p) throws Exception {
    long start=System.nanoTime();
    while (!p.getAsBoolean()) {
      if (System.nanoTime()-start>TimeUnit.SECONDS.toNanos(4))
          throw new AssertionError("condition timeout");
      Thread.sleep(2);
    }
  }
  static Socket connect(AioServer s) throws IOException {
    var c=new Socket(); c.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),s.port(
        )),2000);
    c.setSoTimeout(4000); return c;
  }
  static void send(Socket c,String text) throws IOException {
    c.getOutputStream().write(text.getBytes(StandardCharsets.US_ASCII));
  }
  static String response(Socket c) throws IOException {
    return new String(c.getInputStream().readAllBytes(),StandardCharsets.US_ASCII);
  }
  static String get(AioServer s,String request) throws IOException {
    try(var c=connect(s)) { send(c,request); return response(c); }
  }
```

## Block 10 (PDF page 265)

```text
  ↪  localhost\r\n\r\n"; }
```

## Block 11 (PDF page 265)

```text
s.start();
try(var a=connect(s)) {
   send(a,"GET /hello HTTP/1.1\r\nHost: localhost\r\n\r");
   until(()->s.active()==1);
   check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
   send(a,"\n"); check(response(a).endsWith("\r\n\r\nHello World"));
}
String head=get(s,"HEAD /hello HTTP/1.1\r\nHost: localhost\r\n\r\n");
check(head.startsWith("HTTP/1.1 200")&&head.contains("Content-Length: 11\r\n")&&head.endsWith("\r\n\r\n"));
check(get(s,"GET /hello HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 400"));
until(()->s.active()==0);
```

## Block 12 (PDF page 265)

```text
    ↪  request");
```

## Block 13 (PDF page 265)

```text
s.start();
try(var a=connect(s)) {
   until(()->s.active()==1);
   try(var b=connect(s)) { closed(b); }
   check(s.rejected()==1 && s.active()==1);
   a.shutdownOutput(); closed(a);
   until(()->s.active()==0);
}
check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
```

## Block 14 (PDF page 265)

```text
s.start();
try(var a=connect(s)) { send(a,"GET /health HTTP/1.1\r\n"); closed(a); }
until(()->s.active()==0);
check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
```

## Block 15 (PDF page 266)

```text
      check(s.awaitTermination(5,TimeUnit.SECONDS));
      System.out.println("PASS AIO incomplete request timeout and recovery");
    }
    @SuppressWarnings("try")
    static void shutdown() throws Exception {
      var s=new AioServer(0,2,2,5000);
      try(s) {
        s.start();
        try(var a=connect(s);var b=connect(s)) {
          until(()->s.active()==2);
          s.close(); closed(a); closed(b);
          check(s.awaitTermination(5,TimeUnit.SECONDS));
          check(s.active()==0);
        }
      }
      System.out.println("PASS AIO shutdown closes pending reads and terminates group");
    }
    public static void main(String[] args) throws Exception {
      fragmented(); capacity(); timeout(); shutdown();
    }
}
```

## Block 16 (PDF page 266)

```text
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build AioServer 8080
```

## Block 17 (PDF page 266)

```text
curl -i http://localhost:8080/health
curl -i http://localhost:8080/hello
curl -I http://localhost:8080/hello
```
