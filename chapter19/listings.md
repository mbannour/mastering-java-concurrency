# Chapter 19 — Java NIO and Non-blocking Networking

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 230)

```text
     ACCEPT                                                                                    CLOSED
                                     READ                          WRITE
        new                                         framed                        drained          no
                                    OP_READ                      OP_WRITE
    attachment                                                                                attachment


                                  EOF, deadline, I/O failure, header too
                                                   long
```

## Listing 19.1 NioServer.java — compiled on JDK 21; exercised by NioTest (PDF page 233)

```text
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
/** Single-owner reactor; bounded headers, one GET/HEAD per connection. */
public final class NioServer implements AutoCloseable {
  private final Selector selector;
  private final ServerSocketChannel listener;
  private final int capacity;
  private final long budget;
  private volatile boolean stopping;
  private final java.util.concurrent.atomic.AtomicBoolean started=new java.util.concurrent.atomic.AtomicBoolean();
  private final java.util.concurrent.CountDownLatch terminated=new java.util.concurrent.CountDownLatch(1);
  private int active;
  private static final class Connection {
    final ByteBuffer input=ByteBuffer.allocate(HttpParser.HEADER_LIMIT);
    final long start=System.nanoTime();
    int scanned, tail;
    ByteBuffer output;
  }
  NioServer(int port,int capacity,long millis) throws IOException {
    if(capacity<=0 || millis<=0) throw new IllegalArgumentException();


     this.capacity=capacity; budget=TimeUnit.MILLISECONDS.toNanos(millis);
     selector=Selector.open();
     try {
       listener=ServerSocketChannel.open();
       try {
         listener.configureBlocking(false);
         listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),50);
         listener.register(selector,SelectionKey.OP_ACCEPT);
       } catch(IOException | RuntimeException e) { listener.close(); throw e; }
     } catch(IOException | RuntimeException e) { selector.close(); throw e; }
   }
   int port() throws IOException { return ((InetSocketAddress)listener.getLocalAddress()).getPort(
          ); }
   private void accept() throws IOException {
     // Bound each accept batch so new connections cannot monopolize the loop.
     for(int i=0;i<16;i++) {
       SocketChannel channel=listener.accept();
       if(channel==null) return;
       boolean registered=false;
       try {
          if(active<capacity) {
            channel.configureBlocking(false);
            channel.register(selector,SelectionKey.OP_READ,new Connection());
            active++; registered=true;
          }
       } finally { if(!registered) channel.close(); }
     }
   }
   private void discard(SelectionKey key) {
     if(key.attachment() instanceof Connection) { active--; key.attach(null); }
     key.cancel();
     try { key.channel().close(); } catch(IOException ignored) { }
   }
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
   private void prepare(SelectionKey key,Connection c,byte[] header) throws IOException {
     var stream=new ByteArrayInputStream(header);
     HttpResponse response; boolean head=false;
```

## Block 3 (PDF page 235)

```text
// Parser reads memory only, never the nonblocking socket.
var request=HttpParser.read(new FrameReader((b,left)->stream.read(b),4096));
head=request.method().equals("HEAD");
if(!(head||request.method().equals("GET")))
     response=new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","GET,
```

## Block 4 (PDF page 235)

```text
else response=switch(request.target()) {
   case "/health" -> HttpResponse.text(200,"OK","UP");
   case "/hello" -> HttpResponse.text(200,"OK","Hello World");
   default -> HttpResponse.text(404,"Not Found","Not found");
};
```

## Block 5 (PDF page 235)

```text
  ↪   IOException {
```

## Block 6 (PDF page 235)

```text
     ↪   started/closed");
```

## Block 7 (PDF page 235)

```text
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
```

## Block 8 (PDF page 236)

```text
          for(var key:selector.keys()) discard(key);
        } finally {
          try { selector.close(); } finally { terminated.countDown(); }
        }
      }
      @Override public void close() throws IOException {
        stopping=true;
        selector.wakeup();
        if(started.compareAndSet(false,true)) cleanup();
      }
      boolean awaitTermination(long time,TimeUnit unit) throws InterruptedException { return
            terminated.await(time,unit); }
      public static void main(String[] args) throws Exception {
        try(var server=new NioServer(args.length==0?8080:Integer.parseInt(args[0]),128,5000)) {
          System.out.println("NIO loopback port "+server.port());
          server.run();
        }
      }
  }
```

## Block 9 (PDF page 236)

```text
  PASS partial and zero writes preserve output cursor
  PASS real TCP fragmented request, independent progress, HEAD and invalid header
  PASS idle connection deadline and subsequent recovery
  PASS reactor shutdown and termination
```

## Listing 19.2 NioTest.java — compiled and run on JDK 21: all groups pass (PDF page 236)

```text
  import java.io.*;
  import java.net.*;
  import java.nio.*;
```

## Block 11 (PDF page 237)

```text
var s=new Socket(InetAddress.getLoopbackAddress(),port); s.setSoTimeout(3000); return s;
```

## Block 12 (PDF page 237)

```text
    ↪   s.getOutputStream().write(text.getBytes(StandardCharsets.US_ASCII)); }
```

## Block 13 (PDF page 237)

```text
    ↪   String(s.getInputStream().readAllBytes(),StandardCharsets.US_ASCII); }
```

## Block 14 (PDF page 237)

```text
   send(s,text); return response(s); } }
```

## Block 15 (PDF page 237)

```text
var out=new ByteArrayOutputStream();
var channel=new WritableByteChannel() {
   int calls;
  public int write(ByteBuffer b) { if(calls++==1) return 0; int n=Math.min(3,b.remaining(
          )); for(int i=0;i<n;i++) out.write(b.get()); return n; }
   public boolean isOpen(){return true;} public void close(){}
};
var b=ByteBuffer.wrap("abcdefgh".getBytes(StandardCharsets.US_ASCII));
check(!NioServer.writePending(channel,b)&&b.position()==3);
check(!NioServer.writePending(channel,b)&&b.position()==3);
check(!NioServer.writePending(channel,b)&&b.position()==6);
check(NioServer.writePending(channel,b)&&out.toString(StandardCharsets.US_ASCII).equals(
     "abcdefgh"));
System.out.println("PASS partial and zero writes preserve output cursor");
```

## Block 16 (PDF page 237)

```text
try(var server=new NioServer(0,8,1500);var executor=Executors.newSingleThreadExecutor()) {
   int port=server.port(); var loop=executor.submit(()->{server.run();return null;});
   try(var slow=connect(port)) {
     send(slow,"GET /hello HTTP/1.1\r\nHost: localhost\r\n\r");
     check(request(port,"GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith(
          "UP"));
     send(slow,"\n"); check(response(slow).endsWith("Hello World"));
     var head=request(port,"HEAD /hello HTTP/1.1\r\nHost: localhost\r\n\r\n");
     check(head.contains("Content-Length: 11\r\n")&&head.endsWith("\r\n\r\n"));
     check(request(port,"GET /hello HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 400"));
     System.out.println("PASS real TCP fragmented request, independent progress, HEAD and invalid header");
     try(var idle=connect(port)) { check(idle.getInputStream().read()==-1); }
     check(request(port,"GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith(
          "UP"));
     System.out.println("PASS idle connection deadline and subsequent recovery");
   } finally { server.close(); }


        loop.get(5,TimeUnit.SECONDS); check(server.awaitTermination(2,TimeUnit.SECONDS));
      }
      System.out.println("PASS reactor shutdown and termination");
    }
    public static void main(String[] args) throws Exception { partialWrite(); tcp(); }
}
```

## Block 17 (PDF page 238)

```text
javac --release 21 -Xlint:all -d build src/*.java
java -cp build NioTest
java -cp build NioServer 8080
# In another terminal:
curl -i http://localhost:8080/hello
curl -I http://localhost:8080/hello
curl -i http://localhost:8080/health
bash run-tests.sh
```
