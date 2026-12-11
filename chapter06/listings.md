# Chapter 6 — Task Execution and Worker Pools

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   ExecutorService pool = Executors.newCachedThreadPool();

   while (running) {
       Socket socket = serverSocket.accept();
       pool.submit(() -> handle(socket));
   }
```

## Block 2 (PDF page 84)

```text
try (var executor = Executors.newSingleThreadExecutor()) {
  Future<Integer> result = executor.submit(() -> 42);
  System.out.println(result.get(2, TimeUnit.SECONDS));
}
```

## Listing 6.1 PoolServer.java — compiled on JDK 21; exercised by PoolTest (PDF page 85)

```text
import java.io.*;
import java.net.*;
import java.util.*;


 import java.util.concurrent.*;
 import java.util.concurrent.atomic.AtomicLong;
 /** Fixed platform workers, bounded pending sockets, immediate shutdown. */
 final class PoolServer implements AutoCloseable {
   private final ServerSocket listener;
   private final Router router;
   private final ThreadPoolExecutor pool;
   private final Object guard = new Object();
   private final Set<Socket> owned = new HashSet<>();
   private final AtomicLong rejected = new AtomicLong();
   private boolean started, closed;
   PoolServer(int port, Router router, int workers, int queue) throws IOException {
     if (workers <= 0 || queue <= 0) throw new IllegalArgumentException();
     this.router = Objects.requireNonNull(router);
     pool = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
         new ArrayBlockingQueue<>(queue),
         Thread.ofPlatform().name("loom-pool-", 0)
         .inheritInheritableThreadLocals(false).factory(),
         new ThreadPoolExecutor.AbortPolicy());
     listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
   }
   int port() { return listener.getLocalPort(); }
   int queued() { return pool.getQueue().size(); }
   long rejected() { return rejected.get(); }
   int owned() { synchronized (guard) { return owned.size(); } }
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
         boolean handedOff = false;
         try {
           synchronized (guard) {
             if (closed) return;
             owned.add(socket);
             try {
               pool.execute(new ConnectionTask(socket));
               handedOff = true;
             } catch (RejectedExecutionException e) {
               rejected.incrementAndGet();
             } finally {
               if (!handedOff) owned.remove(socket);


             }
           }
         } finally {
           if (!handedOff) socket.close();
         }
       }
     } finally { close(); }
   }
   private final class ConnectionTask implements Runnable {
     private final Socket socket;
     ConnectionTask(Socket socket) { this.socket = socket; }
     @Override public void run() {
       try (socket) { LoomServer.handle(socket, router); }
       catch (IOException e) { /* isolate transport failure */ }
       finally { forget(); }
     }
     void forget() { synchronized (guard) { owned.remove(socket); } }
   }
   boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
     return pool.awaitTermination(time, unit);
   }
   @Override public void close() throws IOException {
     synchronized (guard) {
       if (closed) return;
       closed = true;
       IOException failure = null;
       try { listener.close(); } catch (IOException e) { failure = e; }
       // Every registered socket, including queued sockets, is closed.
       for (Socket s : owned) {
         try { s.close(); } catch (IOException e) {
           if (failure == null) failure = e; else failure.addSuppressed(e);
         }
       }
       // Queued tasks never execute their finally blocks.
       for (Runnable pending : pool.shutdownNow()) {
         ((ConnectionTask) pending).forget();
       }
       if (failure != null) throw failure;
     }
   }
```

## Listing 6.2 PoolTest.java — compiled and run on JDK 21: all groups pass (PDF page 89)

```text
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
public class PoolTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  static FutureTask<Void> start(PoolServer s) {
    var f = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(f); return f;
  }
  static void until(java.util.function.BooleanSupplier p) throws Exception {
    long start = System.nanoTime();
    while (!p.getAsBoolean()) {
       if (System.nanoTime()-start > TimeUnit.SECONDS.toNanos(3))
           throw new AssertionError("condition timeout");
       Thread.sleep(2);
    }
  }
  static void refused(Socket s) throws Exception {
    try { check(s.getInputStream().read()==-1,"expected closure"); }
    catch (SocketException reset) { /* reset also closes transport */ }
  }
  static String response(Socket s) throws Exception {
    return new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
  }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
    var worker = new AtomicReference<Thread>();
    var router = new Router.Builder().add("GET","/gate",r -> {
       worker.set(Thread.currentThread()); entered.countDown();
       try { if (!release.await(10,TimeUnit.SECONDS)) throw new AssertionError(); }
       catch(InterruptedException e) { Thread.currentThread().interrupt(); }
       return HttpResponse.text(200,"OK","gate");
    }).add("GET","/reuse",r -> HttpResponse.text(200,"OK",
         Boolean.toString(worker.get()==Thread.currentThread()))).build();
    try(var server = new PoolServer(0,router,1,1)) {
       var loop = start(server);
       try(var first=ServerTest.connect(server.port())) {
         ConcurrentTest.send(first,"/gate"); check(entered.await(3,TimeUnit.SECONDS),"gate entered");
         try(var second=ServerTest.connect(server.port())) {
           ConcurrentTest.send(second,"/reuse"); until(()->server.queued()==1);
           try(var third=ServerTest.connect(server.port())) { refused(third); }
           check(server.rejected()==1 && server.owned()==2,"bounded admission");
           System.out.println("PASS real TCP saturation and rejection");
           release.countDown(); check(response(first).contains("200 OK"),"first response");
           check(response(second).endsWith("true"),"same worker reused");
           until(()->server.owned()==0);


              try(var next=ServerTest.connect(server.port())) {
                ConcurrentTest.send(next,"/reuse"); check(response(next).endsWith("true"),"capacity recovered");
              }
              System.out.println("PASS queued connection executes, worker reuse and recovery");
            }
          } finally { release.countDown(); server.close(); }
          loop.get(3,TimeUnit.SECONDS);
          check(server.awaitTermination(3,TimeUnit.SECONDS),"terminated");
        }
        var ready=new CountDownLatch(1); var stop=new CountDownLatch(1);
        var blocking=new Router.Builder().add("GET","/gate",r->{ready.countDown();
          try { stop.await(); } catch(InterruptedException e){Thread.currentThread().interrupt();}
          return HttpResponse.text(200,"OK","done");}).build();
        try(var server=new PoolServer(0,blocking,1,1)) {
          var loop=start(server);
          try(var first=ServerTest.connect(server.port())) {
            ConcurrentTest.send(first,"/gate"); check(ready.await(3,TimeUnit.SECONDS),"active");
            try(var queued=ServerTest.connect(server.port())) {
              until(()->server.queued()==1); server.close(); refused(queued); refused(first);
              check(server.awaitTermination(3,TimeUnit.SECONDS),"pool termination");
              check(server.owned()==0 && server.queued()==0,"no abandoned sockets");
            }
          } finally { stop.countDown(); server.close(); }
          loop.get(3,TimeUnit.SECONDS);
        }
        System.out.println("PASS shutdown closes queued and active sockets, registry drained");
        try(var pool=Executors.newSingleThreadExecutor()) {
          Future<Integer> result=pool.submit(()->42);
          check(result.get(3,TimeUnit.SECONDS)==42,"callable result");
          Future<?> bad=pool.submit(()->{throw new IllegalStateException("lab");});
          try { bad.get(3,TimeUnit.SECONDS); throw new AssertionError("expected failure"); }
          catch(ExecutionException e){check(e.getCause() instanceof IllegalStateException,"cause");}
        }
        System.out.println("PASS Callable result and Future failure propagation");
    }
}
```

## Block 5 (PDF page 90)

```text
PASS real TCP saturation and rejection
PASS queued connection executes, worker reuse and recovery
PASS shutdown closes queued and active sockets, registry drained
PASS Callable result and Future failure propagation
```
