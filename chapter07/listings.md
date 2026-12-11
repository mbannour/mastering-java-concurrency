# Chapter 7 — Cancellation, Deadlines and Graceful Shutdown

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   Future<?> f = pool.submit(() -> renderReport(request));

   if (deadline.hasExpired()) {
       f.cancel(true);          // stop computing, we are out of time
   }
```

## Block 2 (PDF page 94)

```text
 Thread.currentThread().interrupt();
 System.out.println(Thread.currentThread().isInterrupted()); // true
 System.out.println(Thread.interrupted()); // true, clears flag
 System.out.println(Thread.currentThread().isInterrupted()); // false


 PREDICT

 What happens when sleep throws InterruptedException and a catch block ignores it? The interruption
 can be lost and the task continues. Repair by propagating, or restore the status and return. Release
 resources in finally. Do not assume interruption alone unblocks classic platform-thread socket reads;
 close the socket. [3]


 JAVA VERSION NOTE

 On a platform thread, interrupt() does not unblock a classic java.net.Socket read; the server closes the
 socket instead. On a virtual thread the same blocking socket operations are interruptible: interrupting
 the thread unparks it and closes the socket (JEP 444). Code that must work on both kinds of thread



should keep closing the socket as its cancellation mechanism and treat interruption as an additional
signal.

try {
  performInterruptibleWork();
} catch (InterruptedException e) {
  Thread.currentThread().interrupt();
} finally {
  releaseResources();
}
```

## Listing 7.1 Deadline.java — compiled on JDK 21; exercised by CancellationTest and 5 more (PDF page 96)

```text
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;
/** Monotonic elapsed-time budget, shared by successive operations. */
record Deadline(long start, long budget) {
  static Deadline after(long duration, TimeUnit unit) {
    if (duration <= 0) throw new IllegalArgumentException();
    return new Deadline(System.nanoTime(), unit.toNanos(duration));
  }
  long remaining() { return Math.max(0, budget - (System.nanoTime()-start)); }
  long cap(long stageBudget) throws SocketTimeoutException {
    long n = Math.min(stageBudget, remaining());
    if (n <= 0) throw new SocketTimeoutException("deadline exceeded");
    return n;
  }
}
```

## Block 4 (PDF page 97)

```text
byte[] raw = reader.header(HEADER_LIMIT, deadline.cap(BUDGET));
// Validate the parsed fields and content length.
byte[] body = reader.body(size, BODY_LIMIT, deadline.cap(BUDGET));
```

## Block 5 (PDF page 97)

```text
                                          DRAINING
     RUNNING
                     drain             listener closed,                  tasks finish       TERMINATED
     accepting
                                         shutdown()
                                                                         workers exit
                                        grace expires
                                                                                                NOT
                                          FORCING
                                                                                            TERMINATED
                                       close sockets,                    still running
                                                                                               return
                                       shutdownNow()
                                                                                                false
```

## Listing 7.2 DeadlineServer.java — compiled on JDK 21; exercised by CancellationTest and 6 more (PDF page 98)

```text
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
/** Bounded workers, lazy queue expiration and two-phase shutdown. */
final class DeadlineServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final ThreadPoolExecutor pool;
  private final Object guard = new Object();
  private final Set<Socket> owned = new HashSet<>();
  private final AtomicLong rejected = new AtomicLong();
  private boolean started, closed, forced;
  private final long queueMillis, connectionMillis;
  private final AtomicLong expired = new AtomicLong();
  DeadlineServer(int port, Router router, int workers, int queue, long queueMillis, long
      connectionMillis) throws IOException {
    if (workers <= 0 || queue <= 0 || queueMillis <= 0 || connectionMillis <= 0) throw new
        IllegalArgumentException();
    this.queueMillis=queueMillis; this.connectionMillis=connectionMillis;
    this.router = Objects.requireNonNull(router);
    pool = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(queue),
        Thread.ofPlatform().name("loom-pool-", 0)
        .inheritInheritableThreadLocals(false).factory(),
        new ThreadPoolExecutor.AbortPolicy());
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
  }
  long expired() { return expired.get(); }
  boolean draining() { synchronized (guard) { return closed; } }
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
   Deadline queueDeadline = Deadline.after(queueMillis, TimeUnit.MILLISECONDS);
   Deadline connectionDeadline = Deadline.after(connectionMillis,
```

## Block 7 (PDF page 99)

```text
   boolean handedOff = false;
   try {
     synchronized (guard) {
       if (closed) return;
       owned.add(socket);
       try {
         pool.execute(new ConnectionTask(socket, queueDeadline,
              connectionDeadline));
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
```

## Block 8 (PDF page 99)

```text
 this.socket = socket; queueDeadline=q; connectionDeadline=c;
```

## Block 9 (PDF page 99)

```text
 try (socket) {
   if (queueDeadline.remaining()==0 || connectionDeadline.remaining()==0) {
     expired.incrementAndGet(); return;
   }
   LoomServer.handle(socket, router, connectionDeadline, DeadlineServer.this::draining);
 }
 catch (IOException e) { /* isolate transport failure */ }
 finally { forget(); }
```

## Block 10 (PDF page 100)

```text
    void beginDrain() throws IOException {
      synchronized (guard) {
        if (closed) return;
        closed = true;
        try { listener.close(); } finally { pool.shutdown(); }
      }
    }
    boolean shutdownGracefully(long graceSeconds, long forceSeconds)
        throws IOException, InterruptedException {
      if (graceSeconds < 0 || forceSeconds < 0) throw new IllegalArgumentException();
      try {
        beginDrain();
        if (awaitTermination(graceSeconds, TimeUnit.SECONDS)) return true;
        close();
        return awaitTermination(forceSeconds, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        try { close(); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
        throw e;
      }
    }
    @Override public void close() throws IOException {
      synchronized (guard) {
        if (forced) return;
        forced = true;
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
}
```

## Listing 7.3 CancellationTest.java — compiled and run on JDK 21: all groups pass (PDF page 101)

```text
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public class CancellationTest {
  static void check(boolean b,String m) { PoolTest.check(b,m); }
  static FutureTask<Void> start(DeadlineServer s) {
    var f = new FutureTask<Void>(() -> { s.run(); return null; });
    Thread.ofPlatform().daemon().start(f); return f;
  }
  static Router gated(CountDownLatch entered, CountDownLatch release) {
    return new Router.Builder().add("GET","/gate",r->{
       entered.countDown();
       try { release.await(); } catch(InterruptedException e){Thread.currentThread().interrupt();}
       return HttpResponse.text(200,"OK","done");
    }).add("GET","/health",r->HttpResponse.text(200,"OK","UP")).build();
  }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    var entered=new CountDownLatch(1); var release=new CountDownLatch(1);
    try(var s=new DeadlineServer(0,gated(entered,release),1,1,100,10000)) {
       var loop=start(s);
       try(var a=ServerTest.connect(s.port())) {
         ConcurrentTest.send(a,"/gate"); check(entered.await(3,TimeUnit.SECONDS),"entered");
         try(var b=ServerTest.connect(s.port())) {
           ConcurrentTest.send(b,"/health"); PoolTest.until(()->s.queued()==1);
           Thread.sleep(180); release.countDown();
           check(PoolTest.response(a).contains("200 OK"),"active completes");
           PoolTest.refused(b); check(s.expired()==1,"expired count");
         }
       } finally { release.countDown(); s.close(); }
       loop.get(3,TimeUnit.SECONDS); check(s.awaitTermination(3,TimeUnit.SECONDS),"terminated");
    }
    System.out.println("PASS stale queued connection closed without dispatch");
    var e2=new CountDownLatch(1); var r2=new CountDownLatch(1);


        try(var s=new DeadlineServer(0,gated(e2,r2),1,1,3000,10000)) {
          var loop=start(s);
          try(var a=ServerTest.connect(s.port())) {
            ConcurrentTest.send(a,"/gate"); check(e2.await(3,TimeUnit.SECONDS),"entered");
            try(var b=ServerTest.connect(s.port())) {
              ConcurrentTest.send(b,"/health"); PoolTest.until(()->s.queued()==1);
              s.beginDrain(); loop.get(3,TimeUnit.SECONDS); r2.countDown();
              check(PoolTest.response(a).contains("200 OK"),"active completes");
              check(PoolTest.response(b).endsWith("UP"),"queued completes");
              check(s.shutdownGracefully(2,1),"graceful termination");
            }
          } finally { r2.countDown(); }
        }
        System.out.println("PASS graceful drain preserves accepted work");
        var e3=new CountDownLatch(1); var r3=new CountDownLatch(1);
        try(var s=new DeadlineServer(0,gated(e3,r3),1,1,3000,10000)) {
          var loop=start(s);
          try(var a=ServerTest.connect(s.port())) {
            ConcurrentTest.send(a,"/gate"); check(e3.await(3,TimeUnit.SECONDS),"entered");
            try(var b=ServerTest.connect(s.port())) {
              PoolTest.until(()->s.queued()==1);
              check(s.shutdownGracefully(0,2),"forced termination");
              PoolTest.refused(a); PoolTest.refused(b); check(s.owned()==0,"no leak");
            }
          } finally { r3.countDown(); }
          loop.get(3,TimeUnit.SECONDS);
        }
        System.out.println("PASS escalation closes active and queued sockets");
        var ready=new CountDownLatch(1); var cleaned=new CountDownLatch(1);
        var interrupted=new AtomicBoolean();
        try(var pool=Executors.newSingleThreadExecutor()) {
          Future<?> f=pool.submit(()->{try { ready.countDown(); Thread.sleep(10000); }
            catch(InterruptedException ex){interrupted.set(true);
              Thread.currentThread().interrupt();}
            finally{cleaned.countDown();}});
          check(ready.await(3,TimeUnit.SECONDS),"task ready");
          check(f.cancel(true),"cancel accepted");
          try { f.get(); throw new AssertionError(); } catch(CancellationException expected){}
          check(cleaned.await(3,TimeUnit.SECONDS)&&interrupted.get(),"cooperative cleanup");
        }
        System.out.println("PASS Future cancellation and independent cleanup observation");
        var d=Deadline.after(40,TimeUnit.MILLISECONDS);
        Thread.sleep(60);
        try { d.cap(TimeUnit.SECONDS.toNanos(2)); throw new AssertionError(); }
        catch(SocketTimeoutException expected){}
        System.out.println("PASS expired deadline cannot reset stage budget");
    }
}
```

## Block 12 (PDF page 103)

```text
PASS stale queued connection closed without dispatch
PASS graceful drain preserves accepted work
PASS escalation closes active and queued sockets
PASS Future cancellation and independent cleanup observation
PASS expired deadline cannot reset stage budget
```
