# Chapter 20 — Reactor Pattern and Event-Driven Architecture

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Listing 20.1 ReactorServer.java — compiled on JDK 21; exercised by ReactorTest (PDF page 245)

```text
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
/** Single-owner reactor with bounded application offloading. */
public final class ReactorServer implements AutoCloseable {
  private final Selector selector;
  private final ServerSocketChannel listener;
  private final int capacity;
  private final long budget;
  private volatile boolean stopping;
  private final java.util.concurrent.atomic.AtomicBoolean started=new java.util.concurrent.atomic.AtomicBoolean();
  private final java.util.concurrent.CountDownLatch terminated=new java.util.concurrent.CountDownLatch(1);
  private int active;


  private final ThreadPoolExecutor workers;
  private final Semaphore reservations;
  private final ArrayBlockingQueue<Completion> completions;
  private final Callable<String> work;
  private final Object mailbox = new Object();
  private final AtomicInteger stale = new AtomicInteger();
  private record Completion(SelectionKey key, HttpResponse response, boolean head) {}
  int staleCompletions() { return stale.get(); }
  int availableReservations() { return reservations.availablePermits(); }
  private static final class Connection {
    final ByteBuffer input=ByteBuffer.allocate(HttpParser.HEADER_LIMIT);
    final long start=System.nanoTime();
    int scanned, tail;
    ByteBuffer output;
  }
  ReactorServer(int port,int capacity,long millis,int threads,int queue,
      Callable<String> work) throws IOException {
    if(threads<=0 || queue<=0) throw new IllegalArgumentException();
    this.work=Objects.requireNonNull(work);
    int slots=Math.addExact(threads,queue);
    reservations=new Semaphore(slots);
    completions=new ArrayBlockingQueue<>(slots);
    if(capacity<=0 || millis<=0) throw new IllegalArgumentException();
    this.capacity=capacity; budget=TimeUnit.MILLISECONDS.toNanos(millis);
    selector=Selector.open();
    try {
      listener=ServerSocketChannel.open();
      try {
        listener.configureBlocking(false);
        listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),50);
        listener.register(selector,SelectionKey.OP_ACCEPT);
      } catch(IOException | RuntimeException e) { listener.close(); throw e; }
    } catch(IOException | RuntimeException e) { selector.close(); throw e; }
    workers=new ThreadPoolExecutor(threads,threads,0,TimeUnit.SECONDS,
      new ArrayBlockingQueue<>(queue),Thread.ofPlatform().name("reactor-work-",0).factory(),
        new ThreadPoolExecutor.AbortPolicy());
  }
  int port() throws IOException { return ((InetSocketAddress)listener.getLocalAddress()).getPort(
        ); }
  private void accept() throws IOException {
    // Bound each accept batch so new connections cannot monopolize the loop.
    for(int i=0;i<16;i++) {
      SocketChannel channel=listener.accept();
      if(channel==null) return;
      boolean registered=false;
      try {
        if(active<capacity) {
          channel.configureBlocking(false);
          channel.register(selector,SelectionKey.OP_READ,new Connection());


    active++; registered=true;
  }
} finally { if(!registered) channel.close(); }
```

## Block 2 (PDF page 247)

```text
 c.tail=(c.tail<<8)|(c.input.get(c.scanned++)&255);
 if(c.tail==0x0d0a0d0a) {
    byte[] header=Arrays.copyOf(c.input.array(),c.scanned);
    prepare(key,c,header); return;
 }
```

## Block 3 (PDF page 247)

```text
 // Parser reads memory only, never the nonblocking socket.
 var request=HttpParser.read(new FrameReader((b,left)->stream.read(b),4096));
 head=request.method().equals("HEAD");
 if(!(head||request.method().equals("GET")))
      response=new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","GET, HEAD");
 else if(request.target().equals("/work")) { offload(key,head); return; }
 else response=switch(request.target()) {
    case "/health" -> HttpResponse.text(200,"OK","UP");
    case "/hello" -> HttpResponse.text(200,"OK","Hello World");
    default -> HttpResponse.text(404,"Not Found","Not found");
 };
```

## Block 4 (PDF page 247)

```text
   ↪  throws
 IOException {
```

## Block 5 (PDF page 248)

```text
     if(!reservations.tryAcquire()) {
       respond(key,(Connection)key.attachment(),busy(),head); return;
     }
     key.interestOps(0);
     try {
       workers.execute(()-> {
         HttpResponse response=HttpResponse.text(500,"Internal Server Error","");
         try {
           String value=Objects.requireNonNull(work.call());
           if(value.length()<=4096) response=HttpResponse.text(200,"OK",value);
         } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
         catch(Exception e) { /* isolate application failure */ }
         finally {
           synchronized(mailbox) {
             if(!stopping) {
               // One reserved slot per completion; offer cannot fail in a live loop.
               if(!completions.offer(new Completion(key,response,head)))
                   throw new AssertionError("completion capacity invariant");
               selector.wakeup();
             }
           }
         }
       });
     } catch(RejectedExecutionException e) {
       reservations.release();
       respond(key,(Connection)key.attachment(),busy(),head);
     }
   }
   private static HttpResponse busy() {
     return HttpResponse.text(503,"Service Unavailable","Busy");
   }
   private void drainCompletions() throws IOException {
     // Bound each batch even if workers continuously publish.
     for(int i=0;i<16;i++) {
       Completion done=completions.poll();
       if(done==null) return;
       reservations.release();
       var key=done.key();
       if(!key.isValid() || !(key.attachment() instanceof Connection c)) {
         stale.incrementAndGet(); continue;
       }
       if(System.nanoTime()-c.start>=budget) {
         stale.incrementAndGet(); discard(key); continue;
       }
       try { respond(key,c,done.response(),done.head()); }
       catch(IOException e) { discard(key); }
     }
   }
   /** One bounded write attempt; position remains authoritative. */
```

## Block 6 (PDF page 249)

```text
  ↪   IOException {
```

## Block 7 (PDF page 249)

```text
     ↪   started/closed");
```

## Block 8 (PDF page 249)

```text
while(!stopping) {
   drainCompletions();
   if(completions.isEmpty()) selector.select(50);
   else selector.selectNow();
   drainCompletions();
   var it=selector.selectedKeys().iterator();
   while(it.hasNext()) {
      var key=it.next(); it.remove();
      if(!key.isValid()) continue;
      if(key.isAcceptable()) { accept(); continue; }
      var c=(Connection)key.attachment();
      if(System.nanoTime()-c.start>=budget) { discard(key); continue; }
      try {
        if(key.isReadable()) read(key,c);
        else if(key.isWritable() && writePending((SocketChannel)key.channel(),c.output)) discard(key);
      } catch(IOException e) { discard(key); }
   }
   long now=System.nanoTime();
   for(var key:selector.keys()) if(key.attachment() instanceof Connection c && now-c.start>=budget) discard(key);
}
```

## Block 9 (PDF page 249)

```text
for(var key:selector.keys()) discard(key);
```

## Block 10 (PDF page 249)

```text
try { selector.close(); } finally { terminated.countDown(); }
```

## Block 11 (PDF page 249)

```text
   terminated.await(time,unit); }


    boolean awaitWorkers(long time,TimeUnit unit) throws InterruptedException { return workers.awaitTermination(time,unit); }
    public static void main(String[] args) throws Exception {
      try(var server=new ReactorServer(args.length==0?8080:Integer.parseInt(args[0]),128,5000,2,4,
          ()->{Thread.sleep(100);return "Work done";})) {
        System.out.println("Reactor loopback port "+server.port());
        server.run();
      }
    }
}
```

## Block 12 (PDF page 250)

```text
PASS reactor offload, health progress, bounded rejection and failure recovery
PASS expired connection retains reservation until late completion is discarded
```

## Listing 20.2 ReactorTest.java — compiled and run on JDK 21: all groups pass (PDF page 250)

```text
import java.net.Socket;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
final class ReactorTest {
  static void check(boolean b) { if(!b) throw new AssertionError(); }
  static String req(int port,String path) throws Exception {
    return NioTest.request(port,"GET "+path+" HTTP/1.1\r\nHost: localhost\r\n\r\n");
  }
  static Socket send(int port) throws Exception {
    Socket s=NioTest.connect(port);
    NioTest.send(s,"GET /work HTTP/1.1\r\nHost: localhost\r\n\r\n");
    return s;
  }
```

## Block 14 (PDF page 251)

```text
check(System.nanoTime()-start<TimeUnit.SECONDS.toNanos(3));
Thread.sleep(1);
```

## Block 15 (PDF page 251)

```text
int n=calls.incrementAndGet(); entered.countDown();
if(!release.await(5,TimeUnit.SECONDS)) throw new IllegalStateException();
if(n==3) throw new IllegalStateException("injected");
return "Work done";
```

## Block 16 (PDF page 251)

```text
int port=server.port(); var loop=executor.submit(()->{server.run();return null;});
try(var first=send(port)) {
  check(entered.await(3,TimeUnit.SECONDS));
  try(var second=send(port)) {
     until(()->server.availableReservations()==0);
     check(req(port,"/health").endsWith("UP"));
     check(req(port,"/work").startsWith("HTTP/1.1 503"));
     release.countDown();
     check(NioTest.response(first).endsWith("Work done"));
     check(NioTest.response(second).endsWith("Work done"));
  }
  check(req(port,"/work").startsWith("HTTP/1.1 500"));
  check(req(port,"/work").endsWith("Work done"));
  check(server.availableReservations()==2);
} finally { release.countDown(); server.close(); }
loop.get(5,TimeUnit.SECONDS); check(server.awaitWorkers(3,TimeUnit.SECONDS));
```

## Block 17 (PDF page 251)

```text
    ↪  recovery");
```

## Block 18 (PDF page 251)

```text
entered.countDown(); release.await(); return "late";
```

## Block 19 (PDF page 251)

```text
int port=server.port(); var loop=executor.submit(()->{server.run();return null;});
try(var first=send(port)) {
  check(entered.await(3,TimeUnit.SECONDS));
  check(NioTest.response(first).isEmpty());
  check(server.availableReservations()==1);
  release.countDown();
  until(()->server.staleCompletions()==1);


          check(server.availableReservations()==2);
          check(req(port,"/health").endsWith("UP"));
        } finally { release.countDown();server.close(); }
        loop.get(5,TimeUnit.SECONDS);check(server.awaitWorkers(3,TimeUnit.SECONDS));
     }
     System.out.println("PASS expired connection retains reservation until late completion is discarded");
    }
    public static void main(String[] args) throws Exception { overload(); stale(); }
}
```

## Block 20 (PDF page 252)

```text
javac --release 21 -Xlint:all -d build src/*.java
java -cp build ReactorServer 8080
# In another terminal:
curl -i http://localhost:8080/work
curl -i http://localhost:8080/health
# Stop the server before running the standalone tests:
java -cp build ReactorTest
bash run-tests.sh
```
