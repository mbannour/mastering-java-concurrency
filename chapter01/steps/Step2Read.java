import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Step 2: read once and print. Leaves undone: the client gets no reply. Written for this edition. */
public class Step2Read {
  public static void main(String[] args) throws Exception {
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(8080, 50, loopback)) {
      System.out.println("Listening on " + listener.getLocalSocketAddress());
      try (Socket client = listener.accept()) {
        byte[] buffer = new byte[4096];
        int n = client.getInputStream().read(buffer);
        System.out.println("Read " + n + " bytes:");
        String text = new String(buffer, 0, Math.max(n, 0), StandardCharsets.US_ASCII);
        System.out.print(text);
      }
    }
    System.out.println("Done.");
  }
}
