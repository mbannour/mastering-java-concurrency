# Chapter 7 — Cancellation, Deadlines and Graceful Shutdown: listings

Every listing, command and transcript printed in Chapter 7 of this edition, in book order, cleaned of
PDF artifacts. Callout markers are removed from the code and given as numbered notes below each listing.
Transcripts are the book's recordings; `scripts/record-chapter07.sh` produces this machine's versions in
`steps/transcripts/`.

## Compiling the chapter (book page 130)

```text
javac -d out source/*.java
javac -cp out -d out chapter07/steps/*.java
```

## Step 1: InterruptLab (book pages 130–131)

```text
java -cp out InterruptLab

$ java -cp out InterruptLab
   InterruptedException; flag afterwards: false
sleeps, and returns when interrupted   : stopped
sleeps in a loop, and swallows it      : STILL RUNNING 500 ms after interrupt()
sleeps in a loop, restores the flag    : stopped
computes, never checks                 : STILL RUNNING 500 ms after interrupt()
computes, checks the flag as it goes   : stopped
```

## Step 2: FutureLab (book page 132)

```text
java -cp out FutureLab

$ java -cp out FutureLab
get(200 ms) timed out; the task is done: false
cancel(true) returned true
   the Future is done: true; the task has finished cleaning up: false
   half a second later, cleanup finished: true
```

## Step 3: BudgetLab (book page 133)

```text
java -cp out BudgetLab

$ java -cp out BudgetLab
a 200 ms timeout per stage: all three ran, 450 ms in total
one 300 ms deadline: stage 1 may use 200 ms
one 300 ms deadline: stage 2 may use 149 ms
one 300 ms deadline: stage 3 refused, no time left
```

## Listing 7.1 Deadline.java — complete: a budget that can only shrink (book page 134)

Verbatim in [`source/Deadline.java`](../source/Deadline.java) and [`src/Deadline.java`](src/Deadline.java).

```java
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

1. Immutable, so it is safe to share: it can be handed from the acceptor to the queue to a worker with no synchronization.
2. As in Chapter 2. These values mean nothing outside this JVM; across a network, send a remaining duration, never a timestamp.
3. Never negative. Zero means expired.
4. Less, never more: a stage may be given less time than remains. No stage can restart the clock.

## Break it: a request that waited too long to be worth serving (book pages 134–135)

```text
java -cp out RunDeadline 60000

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 1.943150 s)

java -cp out RunDeadline 1000

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
curl: (52) Empty reply from server
   (after 1.919443 s)
$ curl -sS -w '\n' http://127.0.0.1:8080/stats
expired=1 rejected=0
```

## Listing 7.2 DeadlineServer.java — excerpt, lines 78–87 of 133: lazy expiration (book page 135)

The complete class is [`source/DeadlineServer.java`](../source/DeadlineServer.java), reconstructed for this
edition around Listings 7.2 and 7.3.

```java
@Override public void run() {
  try (socket) {
    if (queueDeadline.remaining()==0 || connectionDeadline.remaining()==0) {
      expired.incrementAndGet(); return;
    }
    LoomServer.handle(socket, router, connectionDeadline, DeadlineServer.this::draining);
  }
  catch (IOException e) { /* isolate transport failure */ }
  finally { forget(); }
}
```

1. The connection is closed without being parsed, and the worker is free again in microseconds.
2. One budget now covers parsing, dispatch and every further request on the connection.

## Listing 7.3 DeadlineServer.java — excerpt, lines 100–112 of 133: ask, wait, then insist (book page 136)

```java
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
```

1. Phase one. Closes the listener and calls `pool.shutdown()`: no new connections, and everything already accepted may finish.
2. The method waits and looks.
3. Phase two, only if the grace period ran out: close every socket, `shutdownNow()`, deregister the tasks that never ran.
4. `false` means that even after insisting, something is still running.
5. If the thread performing the shutdown is itself interrupted, it escalates. It does not walk away from a half-stopped server.

## Step 4: DrainLab (book page 137)

```text
java -cp out DrainLab

$ java -cp out DrainLab
A handler that finishes during the grace period:
   shutdownGracefully returned true after 0.0 s
   the client received: HTTP/1.1 200 OK
A handler that waits, and stops when interrupted:
   shutdownGracefully returned true after 0.0 s
   the client received: end of stream, no reply
A handler that ignores interruption:
   shutdownGracefully returned false after 1.0 s
   the client received: end of stream, no reply
```
