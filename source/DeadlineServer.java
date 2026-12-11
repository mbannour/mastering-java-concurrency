// v0.7, deadlines from accept, lazy queue expiry, two-phase shutdown. Reconstructed for this edition from Chapter 7 (Listings 7.2 and 7.3 are lines 78-87 and 100-112); not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
final class DeadlineServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final ThreadPoolExecutor pool;
  private final Object guard = new Object();
  private final Set<Socket> owned = new HashSet<>();
  private final AtomicLong rejected = new AtomicLong();
  private final AtomicLong expired = new AtomicLong();
  private final long queueMillis, connectionMillis;
  private boolean started, closed, forced;
  DeadlineServer(int port, Router router, int workers, int queue,
      long queueMillis, long connectionMillis) throws IOException {
    if (workers <= 0 || queue <= 0 || queueMillis <= 0 || connectionMillis <= 0)
      throw new IllegalArgumentException();
    this.queueMillis = queueMillis;
    this.connectionMillis = connectionMillis;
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
  long expired() { return expired.get(); }
  int owned() { synchronized (guard) { return owned.size(); } }
  boolean draining() { synchronized (guard) { return closed; } }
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
        Deadline queueDeadline = Deadline.after(queueMillis, TimeUnit.MILLISECONDS);
        Deadline connectionDeadline = Deadline.after(connectionMillis, TimeUnit.MILLISECONDS);
        boolean handedOff = false;
        try {
          synchronized (guard) {
            if (closed) return;
            owned.add(socket);
            try {
              pool.execute(new ConnectionTask(socket, queueDeadline, connectionDeadline));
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
    } finally { beginDrain(); }
  }
  private final class ConnectionTask implements Runnable {
    private final Socket socket;
    private final Deadline queueDeadline, connectionDeadline;
    ConnectionTask(Socket socket, Deadline q, Deadline c) {
      this.socket = socket; queueDeadline = q; connectionDeadline = c;
    }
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
    void forget() { synchronized (guard) { owned.remove(socket); } }
  }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return pool.awaitTermination(time, unit);
  }
  void beginDrain() throws IOException {
    synchronized (guard) {
      if (closed) return;
      closed = true;
      try { listener.close(); } finally { pool.shutdown(); }
    }
  }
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
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (forced) return;
      forced = true;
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
