// Reconstructed for this edition from Chapter 21; not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Completion-based, bounded, one-request GET/HEAD teaching server. */
public final class AioServer implements AutoCloseable {
  private final AsynchronousChannelGroup group;
  private final AsynchronousServerSocketChannel listener;
  private final int capacity;
  private final long budget;
  private final Object guard = new Object();
  private final Set<Connection> active = new HashSet<>();
  private boolean started, stopping;
  private long rejected;
  AioServer(int port, int threads, int capacity, long millis)
      throws IOException {
    if (threads <= 0 || capacity <= 0 || millis <= 0)
        throw new IllegalArgumentException();
    this.capacity = capacity;
    budget = TimeUnit.MILLISECONDS.toNanos(millis);
    group = AsynchronousChannelGroup.withFixedThreadPool(threads,
        Thread.ofPlatform().name("aio-", 0)
        .inheritInheritableThreadLocals(false).factory());
    try {
      listener = AsynchronousServerSocketChannel.open(group);
      listener.bind(new InetSocketAddress(
          InetAddress.getLoopbackAddress(), port), 50);
    } catch (IOException | RuntimeException e) {
      group.shutdownNow();
      throw e;
    }
  }
  int port() throws IOException {
    return ((InetSocketAddress) listener.getLocalAddress()).getPort();
  }
  int active() { synchronized (guard) { return active.size(); } }
  long rejected() { synchronized (guard) { return rejected; } }
  void start() {
    synchronized (guard) {
      if (started || stopping) throw new IllegalStateException();
      started = true;
    }
    acceptNext();
  }
  private void acceptNext() {
    try { listener.accept(null, acceptHandler); }
    catch (RuntimeException e) { stopAfterFailure(); }
  }
  private final CompletionHandler<AsynchronousSocketChannel, Void>
      acceptHandler = new CompletionHandler<>() {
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
      stopAfterFailure();
    }
  };
  private void stopAfterFailure() {
    synchronized (guard) { if (stopping) return; stopping = true; }
    try { group.shutdownNow(); } catch (IOException ignored) { }
  }
  private static void closeChannel(Channel ch) { try { ch.close(); } catch (IOException ignored) { } }
  private final class Connection {
    final AsynchronousSocketChannel ch;
    final ByteBuffer input = ByteBuffer.allocate(HttpParser.HEADER_LIMIT);
    final long start = System.nanoTime();
    final AtomicBoolean finished = new AtomicBoolean();
    int scanned, tail;
    ByteBuffer output;
    Connection(AsynchronousSocketChannel ch) { this.ch = ch; }
    long remaining() { return Math.max(0, budget - (System.nanoTime() - start)); }
    void finish() {
      // Reachable from a read, a write, a timeout and shutdown at once; runs exactly once.
      if (!finished.compareAndSet(false, true)) return;
      closeChannel(ch);
      synchronized (guard) { active.remove(this); }
    }
    void readNext() {
      long left = remaining();
      if (finished.get() || left == 0) { finish(); return; }
      try { ch.read(input, left, TimeUnit.NANOSECONDS, this, readHandler); }
      catch (RuntimeException e) { finish(); }
      // No access to input here: completion may already be running.
    }
    void writeNext() {
      long left = remaining();
      if (finished.get() || left == 0) { finish(); return; }
      if (!output.hasRemaining()) { finish(); return; }
      try { ch.write(output, left, TimeUnit.NANOSECONDS, this, writeHandler); }
      catch (RuntimeException e) { finish(); }
    }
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
      var stream = new ByteArrayInputStream(header);
      HttpResponse response; boolean head = false;
      try {
        var r = HttpParser.read(new FrameReader((b,left)->stream.read(b),4096));
        head = r.method().equals("HEAD");
        if (!(head || r.method().equals("GET")))
          response = new HttpResponse(405,"Method Not Allowed",
              new byte[0],"text/plain","GET, HEAD");
        else response = switch (r.target()) {
          case "/health" -> HttpResponse.text(200,"OK","UP");
          case "/hello" -> HttpResponse.text(200,"OK","Hello World");
          default -> HttpResponse.text(404,"Not Found","Not found");
        };
      } catch (IOException invalid) {
        response = HttpResponse.text(400,"Bad Request","");
      }
      var bytes = new ByteArrayOutputStream();
      response.write(bytes,false,head);
      output = ByteBuffer.wrap(bytes.toByteArray());
    }
  }
  private final CompletionHandler<Integer, Connection> readHandler =
      new CompletionHandler<>() {
    public void completed(Integer n, Connection c) {
      try { c.onRead(n); }
      catch (IOException | RuntimeException e) { c.finish(); }
    }
    public void failed(Throwable failure, Connection c) { c.finish(); }
  };
  private final CompletionHandler<Integer, Connection> writeHandler =
      new CompletionHandler<>() {
    public void completed(Integer n, Connection c) {
      if (n < 0) c.finish();
      else c.writeNext();
    }
    public void failed(Throwable failure, Connection c) { c.finish(); }
  };
  @Override public void close() throws IOException {
    synchronized (guard) { stopping = true; }
    // Group closes all channels. Pending handlers still retire their state.
    group.shutdownNow();
  }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return group.awaitTermination(time,unit);
  }
  public static void main(String[] args) throws Exception {
    try (var s = new AioServer(args.length==0?8080:Integer.parseInt(args[0]),2,128,5000)) {
      System.out.println("AIO loopback port " + s.port());
      s.start();
      while (!s.awaitTermination(1,TimeUnit.DAYS)) { }
    }
  }
}
