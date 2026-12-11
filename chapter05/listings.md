# Chapter 5 — Thread-per-Connection Architecture

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   private int handled = 0;

   void onRequest() {
       handled++;                      // one statement: surely atomic?
   }
```

## Block 2 (PDF page 73)

```text
       Acceptor thread                    guard and active set                     Worker thread


     accept() returns: the
1      acceptor owns the
            socket

                        lock; check closed and
                  2
                                capacity


                                          active.add(socket)

                  3                   start(() -> process(socket))


       Start succeeded: ownership has moved to the worker. Start failed or over capacity: the
                    registration is removed and the acceptor closes the socket.

                                                                                  handle(socket,
                                                                          4
                                                                                        router)

                                                                                 finally: close the
                                                                           5
                                                                                        socket

                                                             active.remove(socket);
                                                       6
                                                                  notifyAll()
```

## Listing 5.1 ConcurrentServer.java — compiled on JDK 21; exercised by ConcurrentTest (PDF page 74)

```text
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
/** Bounded platform-thread-per-connection teaching server. */
final class ConcurrentServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final int limit;
  private final Object guard = new Object();
  private final Set<Socket> active = new HashSet<>();
  private final AtomicLong admitted = new AtomicLong();
  private final AtomicLong rejected = new AtomicLong();
  private boolean started, closed;
  ConcurrentServer(int port, Router router, int limit) throws IOException {
    if (limit <= 0) throw new IllegalArgumentException("limit");
    this.router = Objects.requireNonNull(router);
    this.limit = limit;
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
  long admitted() { return admitted.get(); }
  long rejected() { return rejected.get(); }
  int active() { synchronized (guard) { return active.size(); } }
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
            if (active.size() >= limit) {
              rejected.incrementAndGet();
            } else {
              active.add(socket);


        try {
          Thread.ofPlatform().name("loom-connection-" + admitted.get())
              .inheritInheritableThreadLocals(false)
              .start(() -> process(socket));
          handedOff = true;
          admitted.incrementAndGet();
        } finally {
          if (!handedOff) active.remove(socket);
        }
      }
    }
  } finally {
    if (!handedOff) socket.close();
  }
}
```

## Block 4 (PDF page 75)

```text
synchronized (guard) {
  active.remove(socket);
  guard.notifyAll();
}
```

## Block 5 (PDF page 75)

```text
while (!active.isEmpty()) {
  long left = budget - (System.nanoTime() - start);
  if (left <= 0) return false;
  TimeUnit.NANOSECONDS.timedWait(guard, left);
}
return true;
```

## Block 6 (PDF page 75)

```text
if (closed) return;
closed = true;
IOException failure = null;
try { listener.close(); } catch (IOException e) { failure = e; }
for (Socket s : active) {
  try { s.close(); } catch (IOException e) {
    if (failure == null) failure = e; else failure.addSuppressed(e);
  }
}
if (failure != null) throw failure;


        }
    }
}
```

## Block 7 (PDF page 77)

```text
bash run-tests.sh to execute all labs and regressions. Use jcmd -l to find the JVM, then jcmd PID
```

## Listing 5.2 ConcurrentTest.java — compiled and run on JDK 21: all groups pass (PDF page 78)

```text
 import java.net.*;
 import java.nio.charset.StandardCharsets;
 import java.util.concurrent.*;
 import java.util.concurrent.atomic.AtomicInteger;
 public class ConcurrentTest {
   static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
   static FutureTask<Void> start(ConcurrentServer server) {
     var task = new FutureTask<Void>(() -> { server.run(); return null; });
     Thread.ofPlatform().daemon().start(task); return task;
   }
   static void send(Socket s, String path) throws Exception {
     s.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   }
   @SuppressWarnings("try")
   public static void main(String[] args) throws Exception {
     var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
     var router = new Router.Builder().add("GET", "/gate", r -> {
       entered.countDown();
       try { if (!release.await(8, TimeUnit.SECONDS)) throw new AssertionError("gate timeout"); }
       catch (InterruptedException e) { Thread.currentThread().interrupt(); }
       return HttpResponse.text(200,"OK","gate");
     }).add("GET","/health",r -> HttpResponse.text(200,"OK","UP")).build();
     try (var server = new ConcurrentServer(0, router, 2)) {
       var loop = start(server);
       try (var slow = ServerTest.connect(server.port())) {
         send(slow,"/gate"); check(entered.await(3,TimeUnit.SECONDS),"entered");
         try (var fast = ServerTest.connect(server.port())) {
           send(fast,"/health");
           check(new
               String(fast.getInputStream().readAllBytes(),StandardCharsets.US_ASCII). ⌋ contains("200 OK"),"fast response");
         }
         check(release.getCount()==1,"slow still blocked");
         System.out.println("PASS fast HTTP response while slow handler remains blocked");
         server.close(); check(slow.getInputStream().read()==-1,"closed active socket");
         loop.get(3,TimeUnit.SECONDS);
         check(!server.awaitDrained(20,TimeUnit.MILLISECONDS),"handler still active");
       } finally { release.countDown(); }


         check(server.awaitDrained(3,TimeUnit.SECONDS),"drained");
       }
       System.out.println("PASS shutdown closes transport; drain waits for handler cooperation");
       var gate = new CountDownLatch(1); var ready = new CountDownLatch(1);
       var limitedRouter = new Router.Builder().add("GET","/gate",r -> {
         ready.countDown(); try { gate.await(8,TimeUnit.SECONDS); } catch(InterruptedException
              e){Thread.currentThread().interrupt();}
         return HttpResponse.text(200,"OK","gate"); }).build();
       try(var server = new ConcurrentServer(0,limitedRouter,1)) {
         var loop = start(server);
         try(var first=ServerTest.connect(server.port())) {
           send(first,"/gate"); check(ready.await(3,TimeUnit.SECONDS),"ready");
           try(var excess=ServerTest.connect(server.port())) {
              try { check(excess.getInputStream().read()==-1,"rejection EOF"); }
              catch(SocketException acceptable) { /* reset is also a transport refusal */ }
           }
          check(server.active()==1 && server.rejected()==1 && server.admitted()==1,"capacity");
           gate.countDown(); first.getInputStream().readAllBytes();
           check(server.awaitDrained(3,TimeUnit.SECONDS),"capacity restored");
           try(var next=ServerTest.connect(server.port())) { send(next,"/gate");
              check(next.getInputStream().readAllBytes().length>0,"readmitted"); }
           check(server.awaitDrained(3,TimeUnit.SECONDS),"second drain");
           check(server.admitted()==2,"admitted total");
         } finally { gate.countDown(); server.close(); }
         loop.get(3,TimeUnit.SECONDS);
       }
       System.out.println("PASS capacity rejection and recovery");
       var count = new AtomicInteger(); var barrier = new CyclicBarrier(2);
       Runnable broken = () -> { int n=count.get(); try { barrier.await(3,TimeUnit.SECONDS); }
         catch(Exception e){throw new AssertionError(e);} count.set(n+1); };
       var a=new FutureTask<Void>(broken,null); var b=new FutureTask<Void>(broken,null);
       Thread.ofPlatform().start(a); Thread.ofPlatform().start(b); a.get(4,TimeUnit.SECONDS);
       b.get(4,TimeUnit.SECONDS);
       check(count.get()==1,"forced lost update");
       count.set(0); var x=Thread.ofPlatform().start(() -> count.incrementAndGet()); var
           y=Thread.ofPlatform().start(() -> count.incrementAndGet()); x.join(); y.join();
       check(count.get()==2,"atomic increment");
       System.out.println("PASS forced lost update and atomic correction");
   }
```
