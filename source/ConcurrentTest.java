// Reconstructed for this edition: the TCP helper that later test classes call, with the
// signature used at their call sites. Part II completes this test class.
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
public class ConcurrentTest {
  /** Writes one complete GET request for path, asking the server to close afterwards. */
  static void send(Socket s, String path) throws IOException {
    s.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n")
        .getBytes(StandardCharsets.US_ASCII));
  }
  public static void main(String[] args) {
    // Part II completes this test class
  }
}
