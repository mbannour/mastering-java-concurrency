import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Step 4: accept, handle, repeat. Leaves undone: every address gets the same answer. Written for this edition. */
public class Step4Loop {
  public static void main(String[] args) throws Exception {
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(8080, 50, loopback)) {
      System.out.println("Listening on " + listener.getLocalSocketAddress());
      while (true) {
        try (Socket client = listener.accept()) {
          handle(client);
        } catch (IOException e) {
          System.out.println("Client failed: " + e);
        }
      }
    }
  }

  static void handle(Socket client) throws IOException {
    byte[] buffer = new byte[4096];
    int n = client.getInputStream().read(buffer);
    if (n < 0) return;
    String text = new String(buffer, 0, n, StandardCharsets.US_ASCII);
    String requestLine = text.lines().findFirst().orElse("");
    System.out.println(client.getRemoteSocketAddress() + "  " + requestLine);

    byte[] body = "Hello World\n".getBytes(StandardCharsets.UTF_8);
    String head = "HTTP/1.1 200 OK\r\n"
        + "Content-Type: text/plain; charset=utf-8\r\n"
        + "Content-Length: " + body.length + "\r\n"
        + "Connection: close\r\n"
        + "\r\n";
    OutputStream out = client.getOutputStream();
    out.write(head.getBytes(StandardCharsets.US_ASCII));
    out.write(body);
    out.flush();
  }
}
