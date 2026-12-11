import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Step 3: answer one request. Leaves undone: the server stops after one visitor. Written for this edition. */
public class Step3Hello {
  public static void main(String[] args) throws Exception {
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(8080, 50, loopback)) {
      System.out.println("Listening on " + listener.getLocalSocketAddress());
      try (Socket client = listener.accept()) {
        client.getInputStream().read(new byte[4096]);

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
    System.out.println("Done.");
  }
}
