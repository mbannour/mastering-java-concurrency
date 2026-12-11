# Chapter 21 — Asynchronous I/O, Backpressure and Networking Design Trade-offs

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints only excerpts of AioServer; the excerpts below are cut from `source/AioServer.java` by the line numbers the captions give, and that file was reconstructed around them for this edition (author review required). Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter21.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running CompletionLab (book page 294)

```text
javac -d out source/*.java
javac -cp out -d out chapter21/steps/*.java
java -cp out CompletionLab
```

## CompletionLab (book page 294)

```text
$ java -cp out CompletionLab
read() returned after about 0 ms, on thread main; buffer.position() = 0
a second read while the first is outstanding: ReadPendingException
completed(5, "my context") after about 300 ms, on thread aio-0; buffer.position() = 5
read with a 200 ms limit, silent client: failed(InterruptedByTimeoutException) after about 200 ms
```

## Listing 21.1 AioServer.java (lines 92–99 of 172) — excerpt; complete reconstructed file: `source/AioServer.java` (book page 297)

*submit, and let go*

```java
void readNext() {
  long left = remaining();
  if (finished.get() || left == 0) { finish(); return; }
  try { ch.read(input, left, TimeUnit.NANOSECONDS, this, readHandler); }
  catch (RuntimeException e) { finish(); }
  // No access to input here: completion may already be running.
}
void writeNext() {
```

1. Checked before every submission.
2. The remaining budget is the operation's timeout. `this` is the attachment.
3. The author's own comment, and the most important line in the class.

## Listing 21.2 AioServer.java (lines 106–119 of 172) — excerpt; complete reconstructed file: `source/AioServer.java` (book page 297)

*the baton comes back*

```java
void onRead(int n) throws IOException {
  if (finished.get() || n < 0 || remaining() == 0) { finish(); return; }
  while (scanned < input.position()) {
    tail = (tail << 8) | (input.get(scanned++) & 255);
    if (tail == 0x0d0a0d0a) {
      prepare(Arrays.copyOf(input.array(), scanned));
      writeNext();
      return;
    }
  }
  if (!input.hasRemaining()) finish();
  else readNext();
}
void prepare(byte[] header) throws IOException {
```

1. End of stream, or out of time.
2. Chapter 19's resumable search for the blank line, unchanged.
3. prepare built the response (same parser, same response class). Start writing.
4. Submit another read and return. The chain continues later, perhaps on another thread.

## Listing 21.3 AioServer.java (lines 99–106 of 172) — excerpt; complete reconstructed file: `source/AioServer.java` (book page 298)

*write until the buffer is empty*

```java
void writeNext() {
  long left = remaining();
  if (finished.get() || left == 0) { finish(); return; }
  if (!output.hasRemaining()) { finish(); return; }
  try { ch.write(output, left, TimeUnit.NANOSECONDS, this, writeHandler); }
  catch (RuntimeException e) { finish(); }
}
void onRead(int n) throws IOException {
```

1. Everything has been written: close.
2. The write handler calls writeNext again. The buffer's position is the progress.

## Listing 21.4 AioServer.java (lines 55–68 of 172) — excerpt; complete reconstructed file: `source/AioServer.java` (book page 298)

*admission under a monitor, then re-arm*

```java
public void completed(AsynchronousSocketChannel ch, Void ignored) {
  Connection c = null;
  synchronized (guard) {
    if (!stopping && active.size() < capacity) {
      c = new Connection(ch);
      active.add(c);
    } else if (!stopping) rejected++;
  }
  // Re-arm only after admission; no unbounded accepted backlog in user code.
  if (c == null) closeChannel(ch);
  else c.readNext();
  acceptNext();
}
public void failed(Throwable failure, Void ignored) {
```

1. Chapter 10's registry rule.
2. Refused by closing, outside the monitor.
3. Start this connection's chain.
4. One accept outstanding at a time: the next is submitted after this one is settled.

## Version 0.21 with a thousand silent connections (book page 299)

```text
java -cp out RunAio

(in another terminal) opened 1000 silent connections in 0.6 s
$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 0.023825 s)
$ jcmd <pid> Thread.print | grep -c '^"'
22
$ jcmd <pid> Thread.print | grep -c '^"aio-'
2
```

