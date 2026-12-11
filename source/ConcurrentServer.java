// v0.5, bounded platform thread per connection. Reconstructed for this edition from Chapter 5 (Listings 5.2 and 5.3 are lines 39-60 and 74-84); not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
final class ConcurrentServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final int limit;
  private final Object guard = new Object();
  private final Set<Socket> active = new HashSet<>();
  private final AtomicLong admitted = new AtomicLong();
  private final AtomicLong rejected = new AtomicLong();
  private boolean started, closed;
  ConcurrentServer(int port, Router router, int limit) throws IOException {
    if (limit <= 0) throw new IllegalArgumentException("limit");
    this.router = Objects.requireNonNull(router);
    this.limit = limit;
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
  long admitted() { return admitted.get(); }
  long rejected() { return rejected.get(); }
  int active() { synchronized (guard) { return active.size(); } }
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
            if (active.size() >= limit) {
              rejected.incrementAndGet();
            } else {
              active.add(socket);
              try {
                Thread.ofPlatform().name("loom-connection-" + admitted.get())
                    .inheritInheritableThreadLocals(false)
                    .start(() -> process(socket));
                handedOff = true;
                admitted.incrementAndGet();
              } finally {
                if (!handedOff) active.remove(socket);
              }
            }
          }
        } finally {
          if (!handedOff) socket.close();
        }
      }
    } finally { close(); }
  }
  private void process(Socket socket) {
    try (socket) { LoomServer.handle(socket, router); }
    catch (IOException e) { /* one connection's failure stays with that connection */ }
    finally {
      synchronized (guard) {
        active.remove(socket);
        guard.notifyAll();
      }
    }
  }
  boolean awaitDrained(long timeout, TimeUnit unit) throws InterruptedException {
    long budget = unit.toNanos(timeout), start = System.nanoTime();
    synchronized (guard) {
      while (!active.isEmpty()) {
        long left = budget - (System.nanoTime() - start);
        if (left <= 0) return false;
        TimeUnit.NANOSECONDS.timedWait(guard, left);
      }
      return true;
    }
  }
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (closed) return;
      closed = true;
      IOException failure = null;
      try { listener.close(); } catch (IOException e) { failure = e; }
      for (Socket s : active) {
        try { s.close(); } catch (IOException e) {
          if (failure == null) failure = e; else failure.addSuppressed(e);
        }
      }
      if (failure != null) throw failure;
    }
  }
}
