// One asynchronous read, watched: submission returns at once, a second read is refused while the first
// is outstanding, completion runs on a group thread, and a time limit ends in failed(). Written for this edition.
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
public class CompletionLab {
  static long aboutMillis(long since) {
    return Math.round((System.nanoTime() - since) / 1e8) * 100;
  }
  @SuppressWarnings("try") // the silent client is a resource only so that it stays connected and says nothing
  public static void main(String[] args) throws Exception {
    var group = AsynchronousChannelGroup.withFixedThreadPool(2, Thread.ofPlatform().name("aio-", 0).factory());
    try (var listener = AsynchronousServerSocketChannel.open(group)) {
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
      var address = (InetSocketAddress) listener.getLocalAddress();
      try (var client = new Socket(address.getAddress(), address.getPort());
           var ch = listener.accept().get(5, TimeUnit.SECONDS)) {
        var buffer = ByteBuffer.allocate(64);
        var done = new CompletableFuture<String>();
        long submitted = System.nanoTime();
        Thread.ofPlatform().start(() -> sendLater(client, 300));
        ch.read(buffer, "my context", new CompletionHandler<Integer, String>() {
          @Override public void completed(Integer n, String context) {
            done.complete("completed(" + n + ", \"" + context + "\") after about " + aboutMillis(submitted)
                + " ms, on thread " + Thread.currentThread().getName() + "; buffer.position() = " + buffer.position());
          }
          @Override public void failed(Throwable failure, String context) { done.completeExceptionally(failure); }
        });
        System.out.println("read() returned after about " + aboutMillis(submitted) + " ms, on thread "
            + Thread.currentThread().getName() + "; buffer.position() = " + buffer.position());
        try {
          ch.read(ByteBuffer.allocate(64));
          System.out.println("a second read while the first is outstanding: accepted");
        } catch (ReadPendingException e) {
          System.out.println("a second read while the first is outstanding: " + e.getClass().getSimpleName());
        }
        System.out.println(done.get(5, TimeUnit.SECONDS));
      }
      try (var silent = new Socket(address.getAddress(), address.getPort());
           var ch = listener.accept().get(5, TimeUnit.SECONDS)) {
        var outcome = new CompletableFuture<String>();
        long submitted = System.nanoTime();
        ch.read(ByteBuffer.allocate(64), 200, TimeUnit.MILLISECONDS, null, new CompletionHandler<Integer, Void>() {
          @Override public void completed(Integer n, Void unused) {
            outcome.complete("completed(" + n + ") after about " + aboutMillis(submitted) + " ms");
          }
          @Override public void failed(Throwable failure, Void unused) {
            outcome.complete("failed(" + failure.getClass().getSimpleName() + ") after about " + aboutMillis(submitted) + " ms");
          }
        });
        System.out.println("read with a 200 ms limit, silent client: " + outcome.get(5, TimeUnit.SECONDS));
      }
    } finally {
      group.shutdownNow();
      group.awaitTermination(5, TimeUnit.SECONDS);
    }
  }
  static void sendLater(Socket client, long millis) {
    try {
      Thread.sleep(millis);
      client.getOutputStream().write("hello".getBytes(StandardCharsets.US_ASCII));
    } catch (Exception e) {
      System.out.println("client failed: " + e);
    }
  }
}
