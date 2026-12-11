import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Step 3, deliberately broken: the obvious way to stop a server is to close its listener.
 * An idle server stops by throwing, and a connection being served is not touched at all.
 * The server runs on a second thread so that the main thread can close it.
 * Written for this edition.
 */
public class Step3NaiveClose {
  static final class NaiveServer implements AutoCloseable {
    private final ServerSocket listener;

    NaiveServer() throws IOException {
      listener = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
    }

    int port() {
      return listener.getLocalPort();
    }

    void run() throws IOException {
      while (true) {
        try (Socket client = listener.accept()) {
          LoomServer.handle(client);
        }
      }
    }

    @Override public void close() throws IOException {
      listener.close();
    }
  }

  static FutureTask<Void> start(NaiveServer server) {
    var run = new FutureTask<Void>(() -> { server.run(); return null; });
    Thread.ofPlatform().daemon().start(run);
    return run;
  }

  static String outcome(FutureTask<Void> run, long millis) throws InterruptedException {
    try {
      run.get(millis, TimeUnit.MILLISECONDS);
      return "returned normally";
    } catch (TimeoutException e) {
      return "still running";
    } catch (ExecutionException e) {
      return "threw " + e.getCause().getClass().getSimpleName() + ": " + e.getCause().getMessage();
    }
  }

  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    System.out.println("Idle server, then close():");
    try (var server = new NaiveServer()) {
      var run = start(server);
      Thread.sleep(200);
      server.close();
      System.out.println("   run() " + outcome(run, 3000));
    }

    System.out.println("One silent client connected, then close():");
    try (var server = new NaiveServer();
         var client = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
      var run = start(server);
      Thread.sleep(200);
      long closed = System.nanoTime();
      server.close();
      client.setSoTimeout(200);
      try {
        int first = client.getInputStream().read();
        System.out.println(first == -1 ? "   the client sees end of stream" : "   the client received a byte");
      } catch (SocketTimeoutException e) {
        System.out.println("   the client sees nothing: the connection is still open");
      }
      long left = 400 - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - closed);
      System.out.println("   run() 400 ms after close(): " + outcome(run, Math.max(1, left)));
      System.out.println("   run() eventually " + outcome(run, 5000));
    }
  }
}
