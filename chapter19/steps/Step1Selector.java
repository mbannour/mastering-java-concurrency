// Step 1: one thread accepts connections and discards what they send. Leaves undone: it answers nobody. Written for this edition.
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
public class Step1Selector {
  public static void main(String[] args) throws IOException {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    var buffer = ByteBuffer.allocate(4096);
    int open = 0;
    try (var selector = Selector.open(); var listener = ServerSocketChannel.open()) {
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 50);
      listener.configureBlocking(false);
      listener.register(selector, SelectionKey.OP_ACCEPT);
      while (true) {
        selector.select();
        var keys = selector.selectedKeys().iterator();
        while (keys.hasNext()) {
          var key = keys.next(); keys.remove();
          if (key.isAcceptable()) {
            SocketChannel channel;
            while ((channel = listener.accept()) != null) {
              channel.configureBlocking(false);
              channel.register(selector, SelectionKey.OP_READ);
              if (++open % 250 == 0) System.out.println("holding " + open + " open connections, live threads: "
                  + ManagementFactory.getThreadMXBean().getThreadCount());
            }
          } else if (key.isReadable()) {
            buffer.clear();
            int n;
            try { n = ((SocketChannel) key.channel()).read(buffer); } catch (IOException reset) { n = -1; }
            if (n < 0) { key.channel().close(); open--; }
          }
        }
      }
    }
  }
}
