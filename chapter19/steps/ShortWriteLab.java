// A non-blocking write of 8 MiB to a client that is not reading yet, then the repair: keep the buffer and
// write again when the selector reports room. Byte counts depend on the OS socket buffers. Written for this edition.
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.*;
public class ShortWriteLab {
  static final int SIZE = 8 * 1024 * 1024;
  public static void main(String[] args) throws Exception {
    try (var listener = ServerSocketChannel.open()) {
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
      try (var client = SocketChannel.open(listener.getLocalAddress());
           var server = listener.accept();
           var selector = Selector.open();
           var reader = Executors.newSingleThreadExecutor()) {
        server.configureBlocking(false);
        var response = ByteBuffer.allocate(SIZE);
        var accepted = new ArrayList<String>();
        long sent = 0;
        int n;
        // Write until the socket refuses: on some kernels the first refusal comes after a few partial writes.
        while (response.hasRemaining() && (n = server.write(response)) > 0) {
          accepted.add(String.format(Locale.ROOT, "%,d", n));
          sent += n;
        }
        System.out.printf(Locale.ROOT, "asked to write %,d bytes; write() returned %s, and then %s%n", SIZE,
            String.join(", then ", accepted), response.hasRemaining() ? "0" : "nothing was left");
        System.out.printf(Locale.ROOT, "a server that stops here has sent %d%% of the response%n", Math.round(100.0 * sent / SIZE));
        Future<Long> received = reader.submit(() -> drain(client.socket().getInputStream()));
        server.register(selector, SelectionKey.OP_WRITE);
        int writes = accepted.size();
        while (response.hasRemaining()) {
          selector.select();
          selector.selectedKeys().clear();
          if (server.write(response) > 0) writes++;
        }
        server.shutdownOutput();
        System.out.printf(Locale.ROOT, "keeping the remainder and writing again when there is room: %,d bytes received%n",
            received.get(30, TimeUnit.SECONDS));
        System.out.println("  (it took more than one write: " + (writes > 1) + ")");
      }
    }
  }
  static long drain(InputStream in) throws Exception {
    long total = 0;
    byte[] chunk = new byte[64 * 1024];
    for (int n; (n = in.read(chunk)) != -1; ) total += n;
    return total;
  }
}
