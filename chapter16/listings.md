# Chapter 16 — Performance, Scalability and Contention

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Listing 16.1 PerformanceLab.java — compiled on JDK 21; exercised by PerformanceTest (PDF page 202)

```text
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
/** Fixed-work exploratory measurements; not a JMH benchmark. */
final class PerformanceLab {
  record Result(long count, long elapsed, long[] samples) {
    double rate() { return count * 1e9 / elapsed; }
  }
  static long percentile(long[] samples, double p) {
    if (samples.length == 0 || !(p > 0 && p <= 1))
        throw new IllegalArgumentException();
    long[] sorted = samples.clone();
```

## Block 2 (PDF page 203)

```text
throws Exception {
```

## Block 3 (PDF page 203)

```text
List<Future<?>> tasks = new ArrayList<>();
for (int i=0; i<workers; i++) tasks.add(pool.submit(() -> {
  ready.countDown();
  start.await();
  if (striped) for (int j=0;j<iterations;j++) adder.increment();
  else for (int j=0;j<iterations;j++) atomic.incrementAndGet();
  return null;
}));
if (!ready.await(5,TimeUnit.SECONDS)) throw new TimeoutException();
long begin = System.nanoTime();
start.countDown();
for (var task:tasks) task.get(15,TimeUnit.SECONDS);
long elapsed = System.nanoTime()-begin;
long total = striped ? adder.sum() : atomic.get();
if (total != (long)workers*iterations) throw new AssertionError(total);
return new Result(total, elapsed, new long[0]);
```

## Block 4 (PDF page 203)

```text
  workers,64,10000,15000)) {
var acceptor = Executors.newSingleThreadExecutor();
var pool = Executors.newFixedThreadPool(clients);
try {
  var serving = acceptor.submit(() -> { server.run(); return null; });
  var ready = new CountDownLatch(clients);
  var start = new CountDownLatch(1);
  List<Future<long[]>> tasks = new ArrayList<>();
  for(int i=0;i<clients;i++) tasks.add(pool.submit(() -> {
     long[] times = new long[perClient];
     ready.countDown(); start.await();
     for(int j=0;j<perClient;j++) {
       long begin = System.nanoTime();
       try(var socket = new Socket()) {
         socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),
             server.port()),3000);
         socket.setSoTimeout(5000);


                socket.getOutputStream().write(("GET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                String response = new String(socket.getInputStream().readAllBytes(),
                    StandardCharsets.US_ASCII);
                if(!response.startsWith("HTTP/1.1 200 ") || !response.endsWith("\r\n\r\nUP")) throw new IOException(response);
              }
              times[j] = System.nanoTime()-begin;
           }
           return times;
         }));
         if(!ready.await(5,TimeUnit.SECONDS)) throw new TimeoutException();
         long begin = System.nanoTime(); start.countDown();
         long[] samples = new long[clients*perClient]; int pos=0;
         for(var t:tasks) { long[] a=t.get(20,TimeUnit.SECONDS); System.arraycopy(a,0,
                samples,pos,a.length); pos+=a.length; }
         long elapsed=System.nanoTime()-begin;
         server.beginDrain(); serving.get(5,TimeUnit.SECONDS);
         if(!server.awaitTermination(5,TimeUnit.SECONDS)) throw new TimeoutException();
         if(server.rejected()!=0 || server.expired()!=0 || server.owned()!=0) throw new
              AssertionError("unexpected refusal or leak");
         return new Result(samples.length,elapsed,samples);
       } finally { pool.shutdownNow(); acceptor.shutdownNow(); }
    }
  }
  public static void main(String[] args) throws Exception {
    System.out.println("java="+System.getProperty("java.version")+", processors="+Runtime.getRuntime().availableProcessors()+", os="+System.getProperty("os.arch"));
    System.out.println("counter,workers,trial,operations,elapsed_ns,ops_per_s");
    for(int w:new int[]{1,2,4,8}) {
      counter(w,100000,false); counter(w,100000,true);
      for(int trial=1;trial<=3;trial++) for(boolean striped:new boolean[]{trial%2==0,
            trial%2!=0}) {
        var r=counter(w,250000,striped);
        System.out.printf(Locale.ROOT,"%s,%d,%d,%d,%d,%.1f%n",striped?"LongAdder":
            "AtomicLong",w,trial,r.count(),r.elapsed(),r.rate());
      }
    }
    System.out.println( ⌋ "http,workers,clients,trial,requests,elapsed_ns,req_per_s,p50_ms,p95_ms,p99_ms" ⌋ );
     for(int w:new int[]{1,4,8}) {
       http(w,8,15);
       for(int trial=1;trial<=3;trial++) {
         var r=http(w,8,50);
         System.out.printf(Locale.ROOT,"health,%d,8,%d,%d,%d,%.1f,%.3f,%.3f,%.3f%n",w,trial,
             r.count(),r.elapsed(),r.rate(),percentile(r.samples(),.5)/1e6,percentile(r. ⌋ samples(),.95)/1e6,
              percentile(r.samples(),.99)/1e6);


            }
        }
    }
}
```

## Listing 16.2 PerformanceTest.java — compiled and run on JDK 21: all groups pass (PDF page 205)

```text
final class PerformanceTest {
  static void check(boolean b) { if(!b) throw new AssertionError(); }
  public static void main(String[] args) throws Exception {
    long[] values={40,10,30,20};
    check(PerformanceLab.percentile(values,.5)==20);
    check(PerformanceLab.percentile(values,.95)==40);
    check(PerformanceLab.percentile(values,1)==40 && values[0]==40);
    System.out.println("PASS nearest-rank percentiles and input preservation");
    for(boolean striped:new boolean[]{false,true})
        check(PerformanceLab.counter(4,10000,striped).count()==40000);
    System.out.println("PASS counter lab exact totals");
    var r=PerformanceLab.http(2,4,10);
    check(r.count()==40 && r.samples().length==40 && r.elapsed()>0);
    check(PerformanceLab.percentile(r.samples(),.99)>=PerformanceLab.percentile(r.samples ⌋ (),.5));
        System.out.println("PASS TCP performance lab complete responses and cleanup");
    }
}

PASS nearest-rank percentiles and input preservation
PASS counter lab exact totals
PASS TCP performance lab complete responses and cleanup
```

## Block 6 (PDF page 205)

```text
bash run-tests.sh
mkdir -p build
javac --release 21 -Xlint:all -d build src/*.java
java -cp build PerformanceLab
```

## Block 7 (PDF page 206)

```text
jcmd -l
jcmd PID JFR.start name=perf settings=profile duration=60s filename=perf.jfr
jfr summary perf.jfr
jfr print --events jdk.JavaMonitorEnter,jdk.ThreadPark perf.jfr
```
