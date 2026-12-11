// Reconstructed for this edition from Chapter 20; not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
/** Single-owner reactor with bounded application offloading. */
public final class ReactorServer implements AutoCloseable {
  private final Selector selector;
  private final ServerSocketChannel listener;
  private final int capacity;
  private final long budget;
  private volatile boolean stopping;
  private final java.util.concurrent.atomic.AtomicBoolean started=new java.util.concurrent.atomic.AtomicBoolean();
  private final CountDownLatch terminated=new CountDownLatch(1);
  private int active;
  private final ThreadPoolExecutor workers;
  private final Semaphore reservations;
  private final ArrayBlockingQueue<Completion> completions;
  private final Callable<String> work;
  private final Object mailbox=new Object();
  private final AtomicInteger stale=new AtomicInteger();
  private record Completion(SelectionKey key,HttpResponse response,boolean head) {}
  int staleCompletions() { return stale.get(); }
  int availableReservations() { return reservations.availablePermits(); }
  private static final class Connection {
    final ByteBuffer input=ByteBuffer.allocate(HttpParser.HEADER_LIMIT);
    final long start=System.nanoTime();
    int scanned, tail;
    ByteBuffer output;
  }
  ReactorServer(int port,int capacity,long millis,int threads,int queue,
      Callable<String> work) throws IOException {
    if(capacity<=0 || millis<=0 || threads<=0 || queue<=0) throw new IllegalArgumentException();
    this.work=Objects.requireNonNull(work);
    // Every admitted job holds one reservation until the loop consumes its completion.
    int slots=Math.addExact(threads,queue);
    reservations=new Semaphore(slots);
    completions=new ArrayBlockingQueue<>(slots);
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
    workers=new ThreadPoolExecutor(threads,threads,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(queue),Thread.ofPlatform().name("reactor-work-",0).factory(),
        new ThreadPoolExecutor.AbortPolicy());
  }
  int port() throws IOException { return ((InetSocketAddress)listener.getLocalAddress()).getPort(); }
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
    try {
      // Parser reads memory only, never the nonblocking socket.
      var request=HttpParser.read(new FrameReader((b,left)->stream.read(b),4096));
      head=request.method().equals("HEAD");
      if(!(head||request.method().equals("GET")))
        response=new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","GET, HEAD");
      else if(request.target().equals("/work")) { offload(key,head); return; }
      else response=switch(request.target()) {
        case "/health" -> HttpResponse.text(200,"OK","UP");
        case "/hello" -> HttpResponse.text(200,"OK","Hello World");
        default -> HttpResponse.text(404,"Not Found","Not found");
      };
    } catch(IOException invalid) { response=HttpResponse.text(400,"Bad Request",""); }
    respond(key,c,response,head);
  }
  private void respond(SelectionKey key,Connection c,HttpResponse response,boolean head) throws IOException {
    var bytes=new ByteArrayOutputStream();
    response.write(bytes,false,head);
    c.output=ByteBuffer.wrap(bytes.toByteArray());
    key.interestOps(SelectionKey.OP_WRITE);
  }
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
  private static HttpResponse busy() {
    return HttpResponse.text(503,"Service Unavailable","Busy");
  }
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
  /** One bounded write attempt; position remains authoritative. */
  static boolean writePending(WritableByteChannel channel,ByteBuffer pending) throws IOException {
    channel.write(pending);
    return !pending.hasRemaining();
  }
  void run() throws IOException {
    if(!started.compareAndSet(false,true)) throw new IllegalStateException("already started/closed");
    try {
      while(!stopping) {
        drainCompletions();
        if(completions.isEmpty()) selector.select(50);
        else selector.selectNow();
        drainCompletions();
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
  }
  private void cleanup() throws IOException {
    try {
      for(var key:selector.keys()) discard(key);
    } finally {
      try { selector.close(); } finally { workers.shutdownNow(); terminated.countDown(); }
    }
  }
  @Override public void close() throws IOException {
    synchronized(mailbox) { stopping=true; }
    selector.wakeup();
    workers.shutdownNow();
    if(started.compareAndSet(false,true)) cleanup();
  }
  boolean awaitTermination(long time,TimeUnit unit) throws InterruptedException {
    return terminated.await(time,unit); }
  boolean awaitWorkers(long time,TimeUnit unit) throws InterruptedException {
    return workers.awaitTermination(time,unit); }
  public static void main(String[] args) throws Exception {
    try(var server=new ReactorServer(args.length==0?8080:Integer.parseInt(args[0]),128,5000,2,4,
        ()->{Thread.sleep(100);return "Work done";})) {
      System.out.println("Reactor loopback port "+server.port());
      server.run();
    }
  }
}
