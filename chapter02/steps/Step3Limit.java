import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Step 3: room for the largest header the server accepts, and one look at each byte.
 * Leaves undone: bytes that arrive after the blank line are dropped.
 * Written for this edition.
 */
public class Step3Limit {
  static final long HEADER_BUDGET_NANOS = 2_000_000_000L;
  static final int MAX_HEADER_BYTES = 8192;

  static final class HeaderTooLarge extends IOException {
    private static final long serialVersionUID = 1L;
  }

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;

    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 3 listening on " + listener.getLocalSocketAddress());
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
    byte[] header;
    try {
      header = readHeader(client);
    } catch (SocketTimeoutException e) {
      System.out.println(client.getRemoteSocketAddress()
          + "  (header not complete within 2 s)");
      respond(client, 408, "Request Timeout", "Request timeout\n");
      return;
    } catch (HeaderTooLarge e) {
      System.out.println(client.getRemoteSocketAddress()
          + "  (header over " + MAX_HEADER_BYTES + " bytes)");
      respond(client, 431, "Request Header Fields Too Large", "Header too large\n");
      return;
    }
    if (header == null) return;

    String text = new String(header, StandardCharsets.US_ASCII);

    String requestLine = text.lines().findFirst().orElse("");

    String[] parts = requestLine.split(" ");
    if (parts.length != 3) {
      respond(client, 400, "Bad Request", "Bad request\n");
      return;
    }
    switch (parts[1]) {
      case "/hello" -> respond(client, 200, "OK", "Hello World\n");
      case "/health" -> respond(client, 200, "OK", "UP\n");
      default -> respond(client, 404, "Not Found", "Not found\n");
    }
  }

  static byte[] readHeader(Socket client) throws IOException {
    InputStream in = client.getInputStream();
    byte[] header = new byte[MAX_HEADER_BYTES];
    byte[] chunk = new byte[4096];
    int size = 0;
    int tail = 0;
    long start = System.nanoTime();
    while (true) {
      long left = HEADER_BUDGET_NANOS - (System.nanoTime() - start);
      if (left <= 0) throw new SocketTimeoutException("header budget used up");
      client.setSoTimeout((int) (1 + (left - 1) / 1_000_000));
      int n = in.read(chunk);
      if (n < 0) return null;
      for (int i = 0; i < n; i++) {
        if (size == MAX_HEADER_BYTES) throw new HeaderTooLarge();
        header[size++] = chunk[i];
        tail = (tail << 8) | (chunk[i] & 255);
        if (tail == 0x0d0a0d0a) {
          // Bytes i+1 .. n-1 of this chunk came after the blank line.
          // They are dropped.
          return Arrays.copyOf(header, size);
        }
      }
    }
  }

  static void respond(Socket client, int status, String reason, String text)
      throws IOException {
    byte[] body = text.getBytes(StandardCharsets.UTF_8);
    String head = "HTTP/1.1 " + status + " " + reason + "\r\n"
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
