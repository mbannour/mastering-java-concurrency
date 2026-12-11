import java.io.*;
import java.net.*;

final class ManagedServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final Object guard = new Object();
  private Socket active;
  private boolean started, closed;
  ManagedServer(int port, Router router) throws IOException {
    this.router = java.util.Objects.requireNonNull(router);
    listener = new ServerSocket(port,50,InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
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
        try (socket) {
          synchronized (guard) {
            if (closed) return;
            active = socket;
          }
          try { LoomServer.handle(socket, router); }
          catch (IOException e) { /* isolate connection failure */ }
          finally { synchronized (guard) { active = null; } }
        }
      }
    } finally { close(); }
  }
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (closed) return;
      closed = true;
      try { listener.close(); }
      finally { if (active != null) active.close(); }
    }


    }
}
