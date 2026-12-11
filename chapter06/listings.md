# Chapter 6 — Task Execution and Worker Pools: listings

Every listing, command and transcript printed in Chapter 6 of this edition, in book order, cleaned of
PDF artifacts. Callout markers are removed from the code and given as numbered notes below each listing.
Transcripts are the book's recordings; `scripts/record-chapter06.sh` produces this machine's versions in
`steps/transcripts/`.

## Compiling the chapter (book page 118)

```text
javac -d out source/*.java
javac -cp out -d out chapter06/steps/*.java
```

## Step 1: PoolLab (book pages 118–119)

```text
java -cp out PoolLab

$ java -cp out PoolLab
task 1: started a new worker   (workers 1, queued 0)
task 2: started a new worker   (workers 2, queued 0)
task 3: queued   (workers 2, queued 1)
task 4: queued   (workers 2, queued 2)
task 5: queued   (workers 2, queued 3)
task 6: started a new worker   (workers 3, queued 3)
task 7: started a new worker   (workers 4, queued 3)
task 8: REJECTED
releasing the tasks:
   task 2 ran on pool-1-thread-2
   task 7 ran on pool-1-thread-4
   task 4 ran on pool-1-thread-4
   task 5 ran on pool-1-thread-4
   task 1 ran on pool-1-thread-1
   task 3 ran on pool-1-thread-2
   task 6 ran on pool-1-thread-3
a Callable's result, through its Future: 42
a task's exception, through its Future: java.lang.IllegalStateException: inside the task
```

## Listing 6.1 Step2FixedPool.java — excerpt, lines 22–29 of 38: a fixed pool in place of a new thread (book page 120)

The complete program is [`steps/Step2FixedPool.java`](steps/Step2FixedPool.java), written for this edition.

```java
Socket socket = listener.accept();
pool.execute(() -> {
  try (socket) {
    LoomServer.handle(socket, router);
  } catch (IOException e) {
    // one connection's failure stays with that connection
  }
});
```

1. The lambda that used to be a thread's body is now a task, not a thread. Four workers take such tasks in turn.
2. The task owns the socket once a worker runs it. Until then, nothing in this program does.

```text
java -cp out Step2FixedPool

accepted 8: 4 being served, 4 open sockets waiting
accepted 16: 4 being served, 12 open sockets waiting

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 7.714279 s)
```

## Listing 6.2 PoolServer.java — excerpt, lines 18–22 of 94: the policy, in five arguments (book page 121)

The complete class is [`source/PoolServer.java`](../source/PoolServer.java), reconstructed for this edition
around Listings 6.2 to 6.4.

```java
pool = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
    new ArrayBlockingQueue<>(queue),
    Thread.ofPlatform().name("loom-pool-", 0)
    .inheritInheritableThreadLocals(false).factory(),
    new ThreadPoolExecutor.AbortPolicy());
```

1. The pool never grows, so its behaviour under load is exactly: run, queue, reject.
2. A bounded line: the number of connections that may be accepted and not yet started. Each one is an open socket.
3. Workers outlive requests. They should not inherit context from whichever thread happened to create them.
4. Refusal is an exception, which the acceptor can catch.

## Listing 6.3 PoolServer.java — excerpt, lines 46–54 of 94: accept, register, submit (book page 122)

```java
owned.add(socket);
try {
  pool.execute(new ConnectionTask(socket));
  handedOff = true;
} catch (RejectedExecutionException e) {
  rejected.incrementAndGet();
} finally {
  if (!handedOff) owned.remove(socket);
}
```

1. Queued sockets are registered too. The registry now holds sockets that are waiting as well as those being served, hence its new name.
2. `execute`, not `submit`, so that the pool holds the server's own task objects and not `Future` wrappers around them.
3. Overload is an ordinary outcome. It is counted, and the `finally` blocks close the socket.

```text
java -cp out RunPool 2 2

$ curl -sS http://127.0.0.1:8080/health      # two workers busy, two sockets queued
curl: (52) Empty reply from server
$ curl -sS -w '\n' http://127.0.0.1:8080/stats
owned=1 queued=0 rejected=1
```

## Break it: the tasks that never ran (book page 123)

```text
java -cp out ShutdownLab

$ java -cp out ShutdownLab
three tasks submitted: 1 running, 2 queued, 3 resources open
after shutdownNow(): 2 tasks handed back, 2 resources still open
after releasing the tasks that never ran: 0 resources open
```

## Listing 6.4 PoolServer.java — excerpt, lines 81–90 of 94: a shutdown that accounts for queued work (book page 124)

```java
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
```

1. Transports first. Closing every registered socket also wakes any worker blocked on one.
2. Each returned task is deregistered explicitly. This cast is why the loop used `execute`: `submit` would have returned wrappers with no way back to the socket.
