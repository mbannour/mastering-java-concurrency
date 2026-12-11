# Chapter 19 — Java NIO and Non-blocking Networking

Every listing, command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The book prints only excerpts of NioServer; the excerpts below are cut from `source/NioServer.java` by the line numbers the captions give, and that file was reconstructed around them for this edition (author review required). Callout notes are the book's. Transcripts are the book's recordings; `scripts/record-chapter19.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running Step 1 (book page 270)

```text
javac -d out source/*.java
javac -cp out -d out chapter19/steps/*.java
java -cp out Step1Selector
```

## A thousand silent clients against Step1Selector (book page 270)

```text
$ java -cp out IdleClients 1000
opened 1000 silent connections in 0.5 s

holding 250 open connections, live threads: 6
holding 500 open connections, live threads: 6
holding 750 open connections, live threads: 6
holding 1000 open connections, live threads: 6
```

## BufferLab (book page 272)

```text
$ java -cp out BufferLab
allocate(16)                     position=0   limit=16  capacity=16  remaining=16
put 6 bytes (a read from a socket) position=6   limit=16  capacity=16  remaining=10
flip()                           position=0   limit=6   capacity=16  remaining=6
get 3 bytes: "GET"               position=3   limit=6   capacity=16  remaining=3
compact()                        position=3   limit=16  capacity=16  remaining=13
put 5 more bytes                 position=8   limit=16  capacity=16  remaining=8
clear()                          position=0   limit=16  capacity=16  remaining=16
after clear(), byte 0 is still ' ': clear() erases nothing
```

## ShortWriteLab (book page 273)

```text
$ java -cp out ShortWriteLab
asked to write 8,388,608 bytes; write() returned 3,919,872, and then 0
a server that stops here has sent 47% of the response
keeping the remainder and writing again when there is room: 8,388,608 bytes received
  (it took more than one write: true)
```

## Listing 19.1 NioServer.java (lines 91–94 of 137) — excerpt; complete reconstructed file: `source/NioServer.java` (book page 274)

*one attempt; the buffer remembers the rest*

```java
static boolean writePending(WritableByteChannel channel,ByteBuffer pending) throws IOException {
  channel.write(pending);
  return !pending.hasRemaining();
}
```

1. Possibly nothing.
2. If not, stay registered for OP_WRITE and come back when the selector says there is room.

## Listing 19.2 NioServer.java (lines 17–22 of 137) — excerpt; complete reconstructed file: `source/NioServer.java` (book page 274)

*everything one connection needs between events*

```java
private static final class Connection {
  final ByteBuffer input=ByteBuffer.allocate(HttpParser.HEADER_LIMIT);
  final long start=System.nanoTime();
  int scanned, tail;
  ByteBuffer output;
}
```

1. Chapter 3's header limit, now as the size of the buffer. A connection that fills it without finishing its headers is dropped.
2. The deadline travels with the connection.
3. How far the hunt for the blank line has got, and the last four bytes seen. Never rescans.
4. The pending response.

## Listing 19.3 NioServer.java (lines 58–70 of 137) — excerpt; complete reconstructed file: `source/NioServer.java` (book page 275)

*reading: some bytes arrived, perhaps not enough*

```java
private void read(SelectionKey key,Connection c) throws IOException {
  int n=((SocketChannel)key.channel()).read(c.input);
  if(n<0) { discard(key); return; }
  if(n==0) return;
  while(c.scanned<c.input.position()) {
    c.tail=(c.tail<<8)|(c.input.get(c.scanned++)&255);
    if(c.tail==0x0d0a0d0a) {
      byte[] header=Arrays.copyOf(c.input.array(),c.scanned);
      prepare(key,c,header); return;
    }
  }
  if(!c.input.hasRemaining()) discard(key);
}
```

1. The client closed.
2. Permitted. Wait for the next event.
3. A sliding window of four bytes, looking for CRLF CRLF, continuing from where the last event stopped.
4. Only now is the parser called, on bytes already in memory. It never touches the socket.
5. The buffer is full and the headers have not ended.

## Listing 19.4 NioServer.java (lines 98–115 of 137) — excerpt; complete reconstructed file: `source/NioServer.java` (book page 276)

*the event loop*

```java
  while(!stopping) {
    selector.select(50);
    var it=selector.selectedKeys().iterator();
    while(it.hasNext()) {
      var key=it.next(); it.remove();
      if(!key.isValid()) continue;
      if(key.isAcceptable()) { accept(); continue; }
      var c=(Connection)key.attachment();
      if(System.nanoTime()-c.start>=budget) { discard(key); continue; }
      try {
        if(key.isReadable()) read(key,c);
        else if(key.isWritable() && writePending((SocketChannel)key.channel(),c.output)) discard(key);
      } catch(IOException e) { discard(key); }
    }
    long now=System.nanoTime();
    for(var key:selector.keys()) if(key.attachment() instanceof Connection c && now-c.start>=budget) discard(key);
  }
} finally { cleanup(); }
```

1. At most 50 ms, so that deadlines are checked even when no I/O happens.
2. Remove it yourself.
3. Up to sixteen accepts per pass, so a flood of new connections cannot starve the established ones.
4. The deadline.
5. Close only when the whole response has gone.
6. A connection that never becomes ready never appears in the selected set. It is found by this sweep.

## Version 0.19 with a thousand silent connections (book page 276)

```text
java -cp out RunNio

(in another terminal) opened 1000 silent connections in 0.6 s
$ curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:8080/health
UP   (after 0.043891 s)
$ jcmd <pid> Thread.print | grep -c '^"'
19
```

