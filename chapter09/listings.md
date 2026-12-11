# Chapter 9 — Execution Policies and Asynchronous Task Composition: listings

Every listing, command and transcript printed in Chapter 9 of this edition, in book order, cleaned of
PDF artifacts. Callout markers are removed from the code and given as numbered notes below each listing.
Transcripts are the book's recordings; `scripts/record-chapter09.sh` produces this machine's versions in
`steps/transcripts/`.

## Two independent calls (book page 152)

```text
javac -d out source/*.java
javac -cp out -d out chapter09/steps/*.java
java -cp out OverlapLab

$ java -cp out OverlapLab
one after the other: profile + activity after 823 ms
two Futures:         profile + activity after 506 ms
activity failed after 50 ms; get() in order reported it after 501 ms
```

## Step 1: ComposeLab (book pages 153–154)

```text
java -cp out ComposeLab

$ java -cp out ComposeLab
a = 3:  thenApply -> 4, thenCompose -> 6, thenCombine done: false, allOf done: false
b = 5:  thenCombine -> 8, allOf done: true
thenApply ran on:            main
thenApplyAsync ran on:       a new thread (the common pool is too small here)
thenApplyAsync(f, mine) on:  my-executor
a fails: thenApply failed too: true, thenCombine done: false, sibling cancelled: false, exceptionally -> -1
```

The same class file on Java 25 (the recording machine had two processors):

```text
$ $JAVA25_HOME/bin/java -cp out ComposeLab | grep thenApplyAsync
thenApplyAsync ran on:       a common-pool worker
thenApplyAsync(f, mine) on:  my-executor
```

## Step 2: TimeoutLab (book page 155)

```text
java -cp out TimeoutLab

$ java -cp out TimeoutLab
orTimeout(100 ms): the future ended with TimeoutException; the work had ended: false
     the work ran to its end; it was interrupted: false
cancel(true):      the future ended with CancellationException; the work had ended: false
     the work ran to its end; it was interrupted: false
```

## Step 3: PermitLab (book page 156)

```text
java -cp out PermitLab

$ java -cp out PermitLab
permit released when the future completes:
  cancelled while the work is running; permits available: 1
AsyncWork, permit released when the work ends:
  cancelled while the work is running; permits available: 0
  after the work has ended; permits available: 1
```

## Listing 9.1 AsyncWork.java — excerpt, lines 28–51 of 60: the work, not the future, owns the permit (book page 157)

The complete class is [`source/AsyncWork.java`](../source/AsyncWork.java), reconstructed for this edition
around this excerpt and the description that follows it in section 9.3.

```java
public void run() {
  if (result.isDone()) return;
  if (deadline.remaining()==0) {
    result.completeExceptionally(new TimeoutException()); return;
  }
  if (!permits.tryAcquire()) {
    result.completeExceptionally(new RejectedExecutionException("resource busy")); return;
  }
  T value = null; Throwable failure = null;
  try {
    if (result.isDone()) return;
    if (deadline.remaining()==0) throw new TimeoutException();
    value=operation.call();
  } catch (InterruptedException e) {
    Thread.currentThread().interrupt(); failure=e;
  } catch (Throwable e) { failure=e; }
  finally { permits.release(); }
  // Publish only after actual resource cleanup.
  if (failure==null) result.complete(value);
  else {
    result.completeExceptionally(failure);
    if (failure instanceof Error e) throw e;
  }
}
```

1. A cheap exit: cancelled while queued, do nothing. An optimisation, not a protocol; a cancel that arrives a moment later still lets the operation run.
2. Chapter 7: work whose budget ran out in the queue is not started.
3. Chapter 8: the permit is taken by the running task, never by a queued one. A rejected or queued task owns nothing to leak.
4. The invariant: released when the operation returns or throws, whatever has happened to the future in the meantime.
5. Publish last: the world hears the result only after the capacity is back.

## Listing 9.2 Dashboard.java — excerpt, lines 12–36 of 37: fan out, combine, wait within the budget (book page 159)

The complete class is [`source/Dashboard.java`](../source/Dashboard.java), reconstructed for this edition
around this excerpt.

```java
CompletableFuture<String> aggregate(Deadline deadline) {
  var p = profiles.submit(deadline, profile);
  var a = activities.submit(deadline, activity);
  return p.thenCombine(a, (x,y) -> x + " / " + y);
}
HttpResponse handle(HttpRequest request) {
  // Use the connection budget if supplied; cap this endpoint at 750 ms.
  long start = System.nanoTime();
  Deadline parent = request.deadline();
  Deadline d = parent == null ? new Deadline(start,750_000_000L)
      : new Deadline(parent.start(), Math.min(parent.budget(),
      start - parent.start() + 750_000_000L));
  var result=aggregate(d);
  try {
    return HttpResponse.text(200,"OK",result.get(d.remaining(),TimeUnit.NANOSECONDS));
  } catch (TimeoutException e) {
    return HttpResponse.text(503,"Service Unavailable","Dashboard deadline exceeded");
  } catch (InterruptedException e) {
    Thread.currentThread().interrupt();
    return HttpResponse.text(503,"Service Unavailable","Interrupted");
  } catch (ExecutionException | CancellationException e) {
    return HttpResponse.text(503,"Service Unavailable","Dependency unavailable");
  }
}
@Override public void close() { profiles.close(); activities.close(); }
```

1. Fan out. Each dependency has its own `AsyncWork`: two workers, four queue slots, two permits. One slow dependency cannot take the other's threads.
2. Fan in. Both results are required. The combining function is trivial, so it may run on whichever worker finishes last.
3. One budget. The endpoint caps itself at 750 ms but never extends the connection's deadline. Both branches receive the same one.
4. The connection worker waits for work on other pools, never for a task queued on its own.
5. A required dependency failed: 503, not an invented success.

## Step 4: the dashboard (book page 160)

```text
java -cp out LoomServer

$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/dashboard
profile / activity   (after 0.185967 s)
```
