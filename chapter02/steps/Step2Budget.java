import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 2: one time budget for the whole header, however many reads it takes.
 * Leaves undone: within that budget nothing limits how many bytes the server keeps, and
 * every read decodes and searches everything collected so far, so the work grows with the
 * square of the input. Written for this edition.
 */
public class Step2Budget {
  static final long HEADER_BUDGET_NANOS = 2_000_000_000L;

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;

    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 2 listening on " + listener.getLocalSocketAddress());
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
      System.out.println(client.getRemoteSocketAddress() + "  (header not complete within 2 s)");
      respond(client, 408, "Request Timeout", "Request timeout\n");
      return;
    }
    if (header == null) return;
    String text = new String(header, StandardCharsets.US_ASCII);

    String requestLine = text.lines().findFirst().orElse("");
    System.out.println(client.getRemoteSocketAddress() + "  " + requestLine);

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
    var collected = new ByteArrayOutputStream();
    List<Integer> sizes = new ArrayList<>();
    byte[] chunk = new byte[4096];
    long start = System.nanoTime();
    try {
      while (true) {
        long left = HEADER_BUDGET_NANOS - (System.nanoTime() - start);
        if (left <= 0) throw new SocketTimeoutException("header budget used up");
        client.setSoTimeout((int) (1 + (left - 1) / 1_000_000));
        int n = in.read(chunk);
        if (n < 0) return null;
        sizes.add(n);
        collected.write(chunk, 0, n);
        String soFar = collected.toString(StandardCharsets.US_ASCII);
        if (soFar.contains("\r\n\r\n")) return collected.toByteArray();
      }
    } finally {
      System.out.println("  stopped reading after "
          + describe(sizes, collected.size()));
    }
  }

  static String describe(List<Integer> sizes, int total) {
    String reads = sizes.size() + " read(s), " + total + " bytes";
    return sizes.size() <= 6 ? reads + " " + sizes : reads;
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
