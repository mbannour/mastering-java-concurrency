// Deliberately shows what StepContainer's drain does not do (section 25.3): a connection that has had its
// response and stays open for keep-alive is not closed by beginDrain, so shutdownGracefully waits out the
// whole grace interval and returns only because the forced phase closes the socket. A connection that asked
// for Connection: close is gone, and the drain returns at once. Its own client. Written for this edition.
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class KeepAliveDrainLab {
  /** Reads one response by its Content-Length, leaving the connection open. */
  static String readResponse(InputStream in) throws IOException {
    var head = new StringBuilder();
    while (!head.toString().endsWith("\r\n\r\n")) {
      int b = in.read();
      if (b < 0) throw new IOException("closed before the response");
      head.append((char) b);
    }
    int length = 0;
    for (String field : head.toString().split("\r\n"))
      if (field.regionMatches(true, 0, "Content-Length:", 0, 15)) length = Integer.parseInt(field.substring(15).trim());
    in.readNBytes(length);
    return head.substring(0, head.indexOf("\r\n"));
  }

  static void measure(String label, boolean keepAlive) throws Exception {
    var container = new StepContainer(0, 16, c -> "profile", c -> "activity", line -> { });
    Thread acceptor = Thread.ofPlatform().start(() -> {
      try { container.run(); } catch (IOException e) { throw new IllegalStateException(e); }
    });
    try (var client = new Socket()) {
      client.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), container.port()), 2000);
      client.setSoTimeout(5000);
      client.getOutputStream().write(("GET /health HTTP/1.1\r\nHost: localhost\r\n"
          + "Connection: " + (keepAlive ? "keep-alive" : "close") + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
      readResponse(client.getInputStream());
      if (!keepAlive) client.getInputStream().readAllBytes();
      long start = System.nanoTime();
      boolean terminated = container.shutdownGracefully(500, 1000);
      System.out.printf("%-46sshutdownGracefully(0.5 s, 1 s) returned %s after %.1f s%n",
          label, terminated, (System.nanoTime() - start) / 1e9);
    }
    acceptor.join();
  }

  public static void main(String[] args) throws Exception {
    measure("a connection closed after its response:", false);
    measure("an idle keep-alive connection, still open:", true);
  }
}
