import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Checks from outside what ManagedServer promises: an idle server stops and run() returns
 * normally, close() closes the connection being served and is harmless twice, a server runs
 * once, and closing the transport does not stop a handler that is not doing I/O.
 * Written for this edition.
 */
public class LifecycleLab {
  static FutureTask<Void> start(ManagedServer server) {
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
      return "threw " + e.getCause().getClass().getSimpleName();
    }
  }

  static String endOfStream(Socket client) throws Exception {
    client.setSoTimeout(3000);
    return client.getInputStream().read() == -1 ? "end of stream" : "a byte";
  }

  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    System.out.println("Idle server, then close():");
    try (var server = new ManagedServer(0, Router.defaults())) {
      var run = start(server);
      Thread.sleep(200);
      server.close();
      System.out.println("   run() " + outcome(run, 3000));
    }

    System.out.println("One silent client connected, then close() twice:");
    try (var server = new ManagedServer(0, Router.defaults());
         var client = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
      var run = start(server);
      Thread.sleep(200);
      server.close();
      server.close();
      System.out.println("   the client sees " + endOfStream(client));
      System.out.println("   run() " + outcome(run, 3000));
      try {
        server.run();
        System.out.println("   run() a second time: returned");
      } catch (IllegalStateException e) {
        System.out.println("   run() a second time: IllegalStateException");
      }
    }

    var entered = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var gate = new Router.Builder().add("GET", "/gate", r -> {
      entered.countDown();
      try {
        release.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      return HttpResponse.text(200, "OK", "gate");
    }).build();
    try (var server = new ManagedServer(0, gate);
         var client = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
      var run = start(server);
      try {
        client.getOutputStream().write("GET /gate HTTP/1.1\r\nHost: x\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        boolean waiting = entered.await(5, TimeUnit.SECONDS);
        System.out.println("A handler is waiting (entered: " + waiting + "), then close():");
        server.close();
        System.out.println("   the client sees " + endOfStream(client));
        System.out.println("   run() 300 ms later: " + outcome(run, 300));
      } finally {
        release.countDown();
      }
      System.out.println("   run() once the handler is released: " + outcome(run, 5000));
    }
  }}
