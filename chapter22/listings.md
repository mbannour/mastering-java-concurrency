# Chapter 22 — Project Loom and Virtual Threads

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints only excerpts of VirtualServer; the excerpts below are cut from `source/VirtualServer.java` by the line numbers the captions give, and that file was reconstructed around them for this edition (author review required). Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter22.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running ManyThreadsLab (book page 308)

```text
javac -d out source/*.java
javac -cp out -d out chapter22/steps/*.java
java -cp out ManyThreadsLab
```

## ManyThreadsLab (book page 308)

```text
$ java -cp out ManyThreadsLab
  2,000 platform threads: finished in 1.2 s; platform threads in the JVM meanwhile: 2,006
  2,000 virtual threads:  finished in 1.1 s; platform threads in the JVM meanwhile: 9
100,000 virtual threads:  finished in 1.6 s; platform threads in the JVM meanwhile: 9
```

## VirtualThreadLab: 128 tasks that each wait 40 ms (book page 309)

```text
java -cp out VirtualThreadLab
```

```text
$ java -cp out VirtualThreadLab
model,trial,tasks,delay_ms,elapsed_ms,peak_active
platform_pool_8,1,128,40,652.018,8
virtual,1,128,40,46.508,128
platform_pool_8,2,128,40,648.745,8
virtual,2,128,40,45.136,128
platform_pool_8,3,128,40,648.032,8
virtual,3,128,40,43.197,128
```

## Creating virtual threads, in either style (book page 310)

```java
Thread t = Thread.ofVirtual().name("worker").start(task);            // one thread

try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {   // one per task
  Future<String> f = executor.submit(() -> fetch());
}
```

## PinningLab on Java 21 (book page 310)

```text
java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab
```

```text
$ java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab
Java 21, two carrier threads, eight virtual threads sleeping 0.5 s while holding their own lock
   inside synchronized:    2.0 s
   inside a ReentrantLock: 0.5 s
```

## PinningLab on Java 25, the same class files (book page 311)

```text
$ $JAVA25_HOME/bin/java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab
Java 25, two carrier threads, eight virtual threads sleeping 0.5 s while holding their own lock
   inside synchronized:    0.5 s
   inside a ReentrantLock: 0.5 s
```

## FunnelLab (book page 312)

```text
java -cp out FunnelLab
```

```text
$ java -cp out FunnelLab
1000 virtual threads, no limit:     most callers inside the dependency at once: 904
1000 virtual threads, Semaphore(8): most callers inside the dependency at once: 8
```

## Listing 22.1 VirtualServer.java (lines 39–53 of 90) — excerpt; complete reconstructed file: `source/VirtualServer.java` (book page 313)

*accept, admit, start a thread*

```java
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
```

1. Still bounded, by connections, on purpose.
2. `tasks` is a thread-per-task executor. There is no queue and no worker count to tune.

## Listing 22.2 VirtualServer.java (lines 57–63 of 90) — excerpt; complete reconstructed file: `source/VirtualServer.java` (book page 313)

*the handler, on its own thread*

```java
private void serve(Socket socket, Deadline deadline) {
  try (socket) {
    LoomServer.handle(socket, router, deadline, this::stopping);
  } catch (IOException ignored) { /* isolate transport failure */ }
  finally { synchronized (guard) { active.remove(socket); } }
}
@Override public void close() throws IOException {
```

1. The blocking `handle` of Chapter 4, with Chapter 7's deadline. It reads, routes and writes, top to bottom, and blocks whenever it likes.
2. A short monitor with no blocking inside: fine on any release.

## VirtualServer with a thousand silent connections (book pages 313–314)

```text
java -cp out VirtualServer 8080 2000
```

```text
(in another terminal) opened 1000 silent connections in 0.6 s
$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 0.025256 s)
$ jcmd <pid> Thread.print | grep -c '^"'
26
$ jcmd <pid> Thread.dump_to_file -format=json threads.json; grep -c '"loom-vt-' threads.json
1000
```

## A handler that blocks, and a health check a moment later (book page 314)

```text
$ curl -s -o /dev/null -w 'report: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/report &
$ sleep 0.1; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/health; wait
health: 200 after 0.0 s
report: 200 after 0.2 s
```
