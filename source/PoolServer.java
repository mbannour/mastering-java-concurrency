// v0.6, fixed workers and bounded pending sockets. Reconstructed for this edition from Chapter 6 (Listings 6.2 to 6.4 are lines 18-22, 46-54 and 81-90); not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
final class PoolServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final ThreadPoolExecutor pool;
  private final Object guard = new Object();
  private final Set<Socket> owned = new HashSet<>();
  private final AtomicLong rejected = new AtomicLong();
  private boolean started, closed;
  PoolServer(int port, Router router, int workers, int queue) throws IOException {
    if (workers <= 0 || queue <= 0) throw new IllegalArgumentException();
    this.router = Objects.requireNonNull(router);
    pool = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(queue),
        Thread.ofPlatform().name("loom-pool-", 0)
        .inheritInheritableThreadLocals(false).factory(),
        new ThreadPoolExecutor.AbortPolicy());
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
  int queued() { return pool.getQueue().size(); }
  long rejected() { return rejected.get(); }
  int owned() { synchronized (guard) { return owned.size(); } }
  void run() throws IOException {
    synchronized (guard) {
      if (started || closed) throw new IllegalStateException();
      started = true;
    }
    try {
      while (true) {
        Socket socket;
        try { socket = listener.accept(); }
        catch (SocketException e) {
          synchronized (guard) { if (closed) return; }
          throw e;
        }
        boolean handedOff = false;
        try {
          synchronized (guard) {
            if (closed) return;
            owned.add(socket);
            try {
              pool.execute(new ConnectionTask(socket));
              handedOff = true;
            } catch (RejectedExecutionException e) {
              rejected.incrementAndGet();
            } finally {
              if (!handedOff) owned.remove(socket);
            }
          }
        } finally {
          if (!handedOff) socket.close();
        }
      }
    } finally { close(); }
  }
  private final class ConnectionTask implements Runnable {
    private final Socket socket;
    ConnectionTask(Socket socket) { this.socket = socket; }
    @Override public void run() {
      try (socket) { LoomServer.handle(socket, router); }
      catch (IOException e) { /* isolate transport failure */ }
      finally { forget(); }
    }
    void forget() { synchronized (guard) { owned.remove(socket); } }
  }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return pool.awaitTermination(time, unit);
  }
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (closed) return;
      closed = true;
      IOException failure = null;
      try { listener.close(); } catch (IOException e) { failure = e; }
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
      if (failure != null) throw failure;
    }
  }
}
