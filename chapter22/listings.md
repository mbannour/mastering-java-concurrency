# Chapter 22 — Project Loom and Virtual Threads

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
   ExecutorService workers = Executors.newFixedThreadPool(
           200, Thread.ofVirtual().factory());
```

## Block 2 (PDF page 272)

```text
Thread t = Thread.ofVirtual().name("request-1").start(() -> {
  System.out.println(Thread.currentThread().isVirtual());
});
t.join();
```

## Block 3 (PDF page 272)

```text
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
  var result = executor.submit(() -> {
    Thread.sleep(40);
    return 42;
  });


    System.out.println(result.get());
}
```

## Block 4 (PDF page 273)

```text
synchronized (guard) {
  Thread.sleep(100); // Java 21: potential carrier pinning
}
```

## Listing 22.1 VirtualServer.java — compiled on JDK 21; exercised by VirtualServerTest (PDF page 274)

```text
import java.io.*;
import java.net.*;
import java.util.*;
```

## Block 6 (PDF page 275)

```text
if (capacity < 1) throw new IllegalArgumentException("capacity");
this.capacity = capacity;
this.router = Objects.requireNonNull(router);
listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
tasks = Executors.newThreadPerTaskExecutor(Thread.ofVirtual()
    .name("loom-vt-", 0).inheritInheritableThreadLocals(false).factory());
```

## Block 7 (PDF page 275)

```text
synchronized (guard) {
  if (started || stopping) throw new IllegalStateException();
  started = true;
}
try {
  while (true) {
    Socket socket;
    try { socket = listener.accept(); }
    catch (SocketException e) { if (stopping()) return; throw e; }
    boolean handedOff = false;
    try {
      Deadline deadline = Deadline.after(10, TimeUnit.SECONDS);
      synchronized (guard) {
        if (stopping) return;
        if (active.size() >= capacity) { rejected++; }
        else {
          active.add(socket);
          try {
            tasks.execute(() -> serve(socket, deadline));
            handedOff = true;
          } finally {
            if (!handedOff) active.remove(socket);
          }
        }
      }
    } finally { if (!handedOff) socket.close(); }


        }
      } finally { close(); }
    }
    private void serve(Socket socket, Deadline deadline) {
      try (socket) {
        LoomServer.handle(socket, router, deadline, this::stopping);
      } catch (IOException ignored) { /* isolate transport failure */ }
      finally { synchronized (guard) { active.remove(socket); } }
    }
    @Override public void close() throws IOException {
      synchronized (guard) {
        if (stopping) return;
        stopping = true;
        IOException failure = null;
        try { listener.close(); } catch (IOException e) { failure = e; }
        for (Socket s : active) {
          try { s.close(); } catch (IOException e) {
            if (failure == null) failure = e; else failure.addSuppressed(e);
          }
        }
        tasks.shutdownNow();
        if (failure != null) throw failure;
      }
    }
    boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
      return tasks.awaitTermination(time, unit);
    }
    public static void main(String[] args) throws Exception {
      int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
      int cap = args.length < 2 ? 128 : Integer.parseInt(args[1]);
      try (var dashboard = new Dashboard();
      var server = new VirtualServer(port, ResourceRoutes.create(dashboard), cap)) {
        System.out.println("VirtualServer listening on " + server.port());
        server.run();
      }
    }
}
```

## Listing 22.2 VirtualThreadLab.java — compiled on JDK 21; exercised by VirtualServerTest (PDF page 277)

```text
           import java.util.*;
           import java.util.concurrent.*;
           import java.util.concurrent.atomic.AtomicInteger;
           /** Exploratory task experiment, not an HTTP capacity benchmark. */
           public final class VirtualThreadLab {
             record Result(long nanos, int completed, int peak) {}
             static Result trial(boolean virtual, int count, int workers, long millis) throws Exception {
               try (var executor = virtual ? Executors.newVirtualThreadPerTaskExecutor()


                : Executors.newFixedThreadPool(workers)) {
              var active = new AtomicInteger(); var peak = new AtomicInteger();
              var futures = new ArrayList<Future<Integer>>();
              long start = System.nanoTime();
              for (int i=0; i<count; i++) futures.add(executor.submit(() -> {
                if (Thread.currentThread().isVirtual() != virtual) throw new AssertionError();
                int a = active.incrementAndGet(); peak.accumulateAndGet(a, Math::max);
                try { Thread.sleep(millis); return 1; }
                finally { active.decrementAndGet(); }
              }));
              int total=0;
              for (var f : futures) total += f.get(10, TimeUnit.SECONDS);
              if (total != count || active.get()!=0) throw new AssertionError();
              return new Result(System.nanoTime()-start,total,peak.get());
        }
      }
      public static void main(String[] args) throws Exception {
        System.out.println("model,trial,tasks,delay_ms,elapsed_ms,peak_active");
        trial(false,32,8,20); trial(true,32,8,20);
        for (int i=1;i<=3;i++) for (boolean v : new boolean[]{false,true}) {
          var r=trial(v,128,8,40);
          System.out.printf(Locale.ROOT,"%s,%d,%d,40,%.3f,%d%n",v?"virtual":"platform_pool_8", ⌋ i,r.completed(),r.nanos()/1e6,r.peak());
          }
      }
  }
```

## Block 9 (PDF page 278)

```text
  PASS virtual HTTP handler and independent progress
  PASS virtual admission refusal and shutdown cleanup
  PASS comparative task laboratory accounting
```

## Listing 22.3 VirtualServerTest.java — compiled and run on JDK 21: all groups pass (PDF page 278)

```text
  import java.net.*;
  import java.nio.charset.StandardCharsets;
```

## Block 11 (PDF page 279)

```text
return new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
```

## Block 12 (PDF page 279)

```text
var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
var router = new Router.Builder().add("GET","/gate", r -> {
  check(Thread.currentThread().isVirtual(), "virtual handler");
  entered.countDown();
  try { if (!release.await(5,TimeUnit.SECONDS)) throw new AssertionError(); }
  catch (InterruptedException e) { Thread.currentThread().interrupt(); }
  return HttpResponse.text(200,"OK","gate");
}).add("GET","/health",r -> {
  check(Thread.currentThread().isVirtual(),"virtual health");
  return HttpResponse.text(200,"OK","UP");
}).build();
try (var server = new VirtualServer(0,router,2)) {
  var loop = new FutureTask<Void>(() -> {server.run(); return null;});
  Thread.ofPlatform().daemon().start(loop);
  try (var first=ServerTest.connect(server.port())) {
    ConcurrentTest.send(first,"/gate");
    check(entered.await(3,TimeUnit.SECONDS),"entered");
    try (var second=ServerTest.connect(server.port())) {
      ConcurrentTest.send(second,"/health");
      check(response(second).contains("200 OK"),"independent response");
    }
    check(release.getCount()==1,"gate held");
    System.out.println("PASS virtual HTTP handler and independent progress");
    // Wait until the health connection has been deregistered; otherwise 'idle' can be the one refused.
    long settle=System.nanoTime();
    while(server.active()!=1 && System.nanoTime()-settle<TimeUnit.SECONDS.toNanos(3)) Thread.sleep(1);
    check(server.active()==1,"health connection retired");
    try (var idle=ServerTest.connect(server.port())) {
      long start=System.nanoTime();
      while(server.active()!=2 && System.nanoTime()-start<TimeUnit.SECONDS.toNanos(
          3)) Thread.sleep(1);
      check(server.active()==2,"capacity occupied");
      try(var excess=ServerTest.connect(server.port())) {
        try { check(excess.getInputStream().read()==-1,"refusal"); }
        catch(SocketException acceptable) { }
      }
      check(server.rejected()==1,"rejection counted");
      release.countDown(); check(response(first).contains("200 OK"),"released");
      server.close(); check(idle.getInputStream().read()==-1,"idle closed");
    }


          } finally {release.countDown();server.close();}
          loop.get(3,TimeUnit.SECONDS);
          check(server.awaitTermination(3,TimeUnit.SECONDS)&&server.active()==0,"termination");
          System.out.println("PASS virtual admission refusal and shutdown cleanup");
        }
        for(boolean v:new boolean[]{false,true}) {
          var r=VirtualThreadLab.trial(v,16,4,5);
          check(r.completed()==16 && r.peak()<= (v?16:4),"task accounting");
        }
        System.out.println("PASS comparative task laboratory accounting");
    }
}
```

## Block 13 (PDF page 280)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build VirtualThreadLab
java -cp build VirtualServerTest
java -cp build VirtualServer 8080 128
```
