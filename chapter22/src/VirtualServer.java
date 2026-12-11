// Reconstructed for this edition from Chapter 22 (Listings 22.1 and 22.2 are lines 39-53 and 57-63); not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
public final class VirtualServer implements AutoCloseable {
  private final Object guard = new Object();
  private final Set<Socket> active = new HashSet<>();
  private final ServerSocket listener;
  private final Router router;
  private final int capacity;
  private final ExecutorService tasks;
  private boolean started, stopping;
  private int rejected;
  VirtualServer(int port, Router router, int capacity) throws IOException {
    if (capacity < 1) throw new IllegalArgumentException("capacity");
    this.capacity = capacity;
    this.router = Objects.requireNonNull(router);
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
    tasks = Executors.newThreadPerTaskExecutor(Thread.ofVirtual()
        .name("loom-vt-", 0).inheritInheritableThreadLocals(false).factory());
  }
  int port() { return listener.getLocalPort(); }
  boolean stopping() { synchronized (guard) { return stopping; } }
  int rejected() { synchronized (guard) { return rejected; } }
  int activeConnections() { synchronized (guard) { return active.size(); } }
  void run() throws IOException {
    synchronized (guard) {
      if (started || stopping) throw new IllegalStateException();
      started = true;
    }
    try {
      while (true) {
        Socket socket;
        try { socket = listener.accept(); }
        catch (SocketException e) { if (stopping()) return; throw e; }
        boolean handedOff = false;
        try {
          Deadline deadline = Deadline.after(10, TimeUnit.SECONDS);
          synchronized (guard) {
            if (stopping) return;
            if (active.size() >= capacity) { rejected++; }
            else {
              active.add(socket);
              try {
                tasks.execute(() -> serve(socket, deadline));
                handedOff = true;
              } finally {
                if (!handedOff) active.remove(socket);
              }
            }
          }
        } finally { if (!handedOff) socket.close(); }
      }
    } finally { close(); }
  }
  private void serve(Socket socket, Deadline deadline) {
    try (socket) {
      LoomServer.handle(socket, router, deadline, this::stopping);
    } catch (IOException ignored) { /* isolate transport failure */ }
    finally { synchronized (guard) { active.remove(socket); } }
  }
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (stopping) return;
      stopping = true;
      IOException failure = null;
      try { listener.close(); } catch (IOException e) { failure = e; }
      for (Socket s : active) {
        try { s.close(); } catch (IOException e) {
          if (failure == null) failure = e; else failure.addSuppressed(e);
        }
      }
      tasks.shutdownNow();
      if (failure != null) throw failure;
    }
  }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return tasks.awaitTermination(time, unit);
  }
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    int cap = args.length < 2 ? 128 : Integer.parseInt(args[1]);
    // INTEGRATION: becomes `try (var dashboard = new Dashboard();` once ResourceRoutes (Part IV) exists
    try (var server = new VirtualServer(port, Router.defaults(), cap)) { // INTEGRATION: ResourceRoutes.create(dashboard)
      System.out.println("VirtualServer listening on " + server.port());
      server.run();
    }
  }
}
