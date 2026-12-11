# Chapter 20 — Reactor Pattern and Event-Driven Architecture

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints only excerpts of ReactorServer; the excerpts below are cut from `source/ReactorServer.java` by the line numbers the captions give, and that file was reconstructed around them for this edition (author review required). Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter20.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running Step 1 (book page 282)

```text
javac -d out source/*.java
javac -cp out -d out chapter20/steps/*.java
java -cp out Step1Inline
```

## Step1Inline: /work, then /health 0.2 s later (book page 282)

```text
$ curl -s -o /dev/null -w 'work:   %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/work &
$ sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/health; wait
health: 200 after 0.8 s
work:   200 after 1.0 s
```

## Listing 20.1 ReactorServer.java (lines 114–142 of 217) — excerpt; complete reconstructed file: `source/ReactorServer.java` (book page 284)

*handing work out*

```java
private void offload(SelectionKey key,boolean head) throws IOException {
  if(!reservations.tryAcquire()) {
    respond(key,(Connection)key.attachment(),busy(),head); return;
  }
  key.interestOps(0);
  try {
    workers.execute(()-> {
      HttpResponse response=HttpResponse.text(500,"Internal Server Error","");
      try {
        String value=Objects.requireNonNull(work.call());
        if(value.length()<=4096) response=HttpResponse.text(200,"OK",value);
      } catch(InterruptedException e) { Thread.currentThread().interrupt(); }
      catch(Exception e) { /* isolate application failure */ }
      finally {
        synchronized(mailbox) {
          if(!stopping) {
            // One reserved slot per completion; offer cannot fail in a live loop.
            if(!completions.offer(new Completion(key,response,head)))
              throw new AssertionError("completion capacity invariant");
            selector.wakeup();
          }
        }
      }
    });
  } catch(RejectedExecutionException e) {
    reservations.release();
    respond(key,(Connection)key.attachment(),busy(),head);
  }
}
```

1. No reservation, no work: an immediate 503. See Step 3.
2. While the work runs, the loop wants nothing from this connection.
3. From here the code runs on a worker. It uses key only as a ticket number.
4. On a worker thread. The loop is back in select(), serving everyone else.
5. An immutable record into a thread-safe queue. This is the only thing that crosses back.
6. The loop may be asleep in select(). Without this, the reply would wait up to 50 ms.
7. Give the reservation back and answer 503.

## Listing 20.2 ReactorServer.java (lines 146–162 of 217) — excerpt; complete reconstructed file: `source/ReactorServer.java` (book page 285)

*taking results in, on the loop*

```java
private void drainCompletions() throws IOException {
  // Bound each batch even if workers continuously publish.
  for(int i=0;i<16;i++) {
    Completion done=completions.poll();
    if(done==null) return;
    reservations.release();
    var key=done.key();
    if(!key.isValid() || !(key.attachment() instanceof Connection c)) {
      stale.incrementAndGet(); continue;
    }
    if(System.nanoTime()-c.start>=budget) {
      stale.incrementAndGet(); discard(key); continue;
    }
    try { respond(key,c,done.response(),done.head()); }
    catch(IOException e) { discard(key); }
  }
}
```

1. At most sixteen per pass, so a burst of results cannot starve the sockets.
2. Released when the loop consumes the result, not when the worker finishes.
3. Step 4.
4. The loop serialises the response and registers for OP_WRITE, exactly as in Chapter 19.

## Version 0.20: the same two requests (book page 285)

```text
java -cp out RunReactor

$ curl -s -o /dev/null -w 'work:   %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/work &
$ sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:8080/health; wait
health: 200 after 0.0 s
work:   200 after 1.0 s
```

## Listing 20.3 ReactorServer.java (lines 171–176 of 217) — excerpt; complete reconstructed file: `source/ReactorServer.java` (book page 286)

*results before and after waiting*

```java
while(!stopping) {
  drainCompletions();
  if(completions.isEmpty()) selector.select(50);
  else selector.selectNow();
  drainCompletions();
  var it=selector.selectedKeys().iterator();
```

1. Before waiting.
2. Sleep only if the tray is empty.
3. More results are pending: look at the sockets without sleeping, then come back.
4. After waking, since the bell may be why it woke.

## Eight requests at once (book page 287)

```text
$ for i in 1 2 3 4 5 6 7 8; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:8080/work & done; wait
503 after 0.0 s
503 after 0.0 s
200 after 1.0 s
200 after 1.0 s
200 after 2.0 s
200 after 2.0 s
200 after 3.0 s
200 after 3.0 s
(refused: 2, served: 6)
```

## StaleLab (book page 287)

```text
$ java -cp out StaleLab
client: connection closed with no reply after 0.5 s
at that moment:  stale completions 0, reservations available 5 of 6
one second on:   stale completions 1, reservations available 6 of 6
```

