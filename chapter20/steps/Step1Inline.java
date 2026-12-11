// Step 1, deliberately broken: Chapter 19's loop calls a one-second /work handler inline, so every other
// connection waits for it. Also simplified (no deadlines, no limits, no partial-write state): do not reuse.
// Usage: Step1Inline [PORT]. Written for this edition.
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
public class Step1Inline {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    try (var selector = Selector.open(); var listener = ServerSocketChannel.open()) {
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 50);
      listener.configureBlocking(false);
      listener.register(selector, SelectionKey.OP_ACCEPT);
      System.out.println("Step1Inline listening on port " + port);
      while (true) {
        selector.select();
        var keys = selector.selectedKeys().iterator();
        while (keys.hasNext()) {
          var key = keys.next(); keys.remove();
          if (key.isAcceptable()) {
            for (SocketChannel channel; (channel = listener.accept()) != null; ) {
              channel.configureBlocking(false);
              channel.register(selector, SelectionKey.OP_READ, ByteBuffer.allocate(8192));
            }
          } else if (key.isReadable()) {
            try { serve(key); } catch (IOException e) { key.channel().close(); }
          }
        }
      }
    }
  }
  static void serve(SelectionKey key) throws IOException, InterruptedException {
    var channel = (SocketChannel) key.channel();
    var input = (ByteBuffer) key.attachment();
    if (channel.read(input) < 0) { channel.close(); return; }
    String text = new String(input.array(), 0, input.position(), StandardCharsets.US_ASCII);
    if (!text.contains("\r\n\r\n")) return;
    String status = "200 OK", body = switch (text.substring(0, text.indexOf("\r\n"))) {
      case "GET /work HTTP/1.1" -> work();
      case "GET /health HTTP/1.1" -> "UP";
      default -> { status = "404 Not Found"; yield "Not found"; }
    };
    var response = ByteBuffer.wrap(("HTTP/1.1 " + status + "\r\nContent-Length: " + body.length()
        + "\r\nConnection: close\r\n\r\n" + body).getBytes(StandardCharsets.US_ASCII));
    while (response.hasRemaining()) channel.write(response);
    channel.close();
  }
  /** The slow handler, called on the event loop thread. */
  static String work() throws InterruptedException {
    Thread.sleep(1000);
    return "Work done";
  }
}
