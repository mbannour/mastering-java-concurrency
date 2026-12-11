# Chapter 5 — Thread-per-Connection Architecture: listings

Every listing, command and transcript printed in Chapter 5 of this edition, in book order, cleaned of
PDF artifacts. Callout markers are removed from the code and given as numbered notes below each listing.
Transcripts are the book's recordings; `scripts/record-chapter05.sh` produces this machine's versions in
`steps/transcripts/`.

## Part I's confession (book page 103)

```text
$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 1.924310 s)
```

## Compiling the chapter (book page 104)

```text
javac -d out source/*.java
javac -cp out -d out chapter05/steps/*.java
```

## Listing 5.1 Step2ThreadEach.java — excerpt, lines 18–27 of 35: a thread for every connection (book page 105)

The complete program is [`steps/Step2ThreadEach.java`](steps/Step2ThreadEach.java), written for this edition.

```java
while (true) {
  Socket socket = listener.accept();
  Thread.ofPlatform().name("connection-" + accepted).start(() -> {
    try (socket) {
      LoomServer.handle(socket, router);
    } catch (IOException e) {
      // one connection's failure stays with that connection
    }
  });
  accepted++;
```

1. The acceptor no longer closes the socket. It is about to give it away (no try-with-resources here).
2. `start()` creates a new thread and returns at once. Calling `run()` instead would execute the body on the acceptor's own thread, and nothing would have changed.
3. The thread that received the socket is the one that closes it.
4. The protocol loop of Chapter 4, unchanged. One thread per connection: a keep-alive connection's four requests are all served by the same thread.

```text
java -cp out Step2ThreadEach

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 0.017017 s)
```

## Break it: a thousand clients with nothing to say (book page 106)

```text
$ java -cp out IdleClients 1000
opened 1000 silent connections in 0.6 s

accepted 250 connections, live threads: 251
accepted 500 connections, live threads: 501
accepted 750 connections, live threads: 751
accepted 1000 connections, live threads: 1001
```

## Break it again: who is counting? (book page 107)

```text
java -cp out LostUpdateLab

$ java -cp out LostUpdateLab
plain++ twice a million times: 1941736   (58264 lost)
read, wait for the other, write: 1
incrementAndGet from two threads: 2
```

## Listing 5.2 ConcurrentServer.java — excerpt, lines 39–60 of 99: handing a socket to another thread (book page 110)

The complete class is [`source/ConcurrentServer.java`](../source/ConcurrentServer.java), reconstructed for this
edition around this excerpt and Listing 5.3.

```java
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
```

1. A socket has exactly one owner at every instant. This flag records whether ownership has moved.
2. The capacity check and the add below it happen under the same lock. Checked separately, two threads could each see room for one.
3. Registered before the thread starts, so that `close()` can always find it.
4. The operating system may refuse another thread. The `finally` below undoes the registration when it does.
5. One line covers a refusal at the limit, a failed start and a server that is closing: the socket is still ours, so we close it.

## Running ConcurrentServer with a limit of two (book page 112)

```text
java -cp out RunConcurrent 2

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 0.019965 s)

$ curl -sS http://127.0.0.1:8080/health      # two silent clients hold both places
curl: (52) Empty reply from server
$ curl -sS -w '\n' http://127.0.0.1:8080/stats
admitted=4 rejected=1 active=1
```

## What is a waiting thread doing? (book page 112)

```text
$ jcmd <pid> Thread.print | grep -A1 loom-connection
"loom-connection-0"
   java.lang.Thread.State: RUNNABLE
```

## Listing 5.3 ConcurrentServer.java — excerpt, lines 74–84 of 99: waiting for a condition, with a limit (book page 113)

```java
boolean awaitDrained(long timeout, TimeUnit unit) throws InterruptedException {
  long budget = unit.toNanos(timeout), start = System.nanoTime();
  synchronized (guard) {
    while (!active.isEmpty()) {
      long left = budget - (System.nanoTime() - start);
      if (left <= 0) return false;
      TimeUnit.NANOSECONDS.timedWait(guard, left);
    }
    return true;
  }
}
```

1. The condition is tested again after every wake-up (a loop, not an `if`). Being woken is not proof that it holds.
2. The budget of Chapter 2, applied to a wait.
3. `wait` gives up the lock while the thread sleeps and takes it again before returning. That is why workers can get in to remove their sockets.
