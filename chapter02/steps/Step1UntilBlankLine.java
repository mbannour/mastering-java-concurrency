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
 * Step 1: keep reading until the blank line that ends the head of a request.
 * Leaves undone: the two-second timeout applies to each read, so a client that sends one
 * byte at a time is never cut off, and nothing limits what is kept. Written for this edition.
 */
public class Step1UntilBlankLine {
  static final int READ_TIMEOUT_MILLIS = 2000;

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;

    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("Step 1 listening on " + listener.getLocalSocketAddress());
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
    client.setSoTimeout(READ_TIMEOUT_MILLIS);
    byte[] header;
    try {
      header = readHeader(client);
    } catch (SocketTimeoutException e) {
      System.out.println(client.getRemoteSocketAddress() + "  (silent for 2 s)");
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
    while (true) {
      int n = in.read(chunk);
      if (n < 0) return null;
      sizes.add(n);
      collected.write(chunk, 0, n);
      String soFar = collected.toString(StandardCharsets.US_ASCII);
      if (soFar.contains("\r\n\r\n")) {
        System.out.println("  header complete after "
            + describe(sizes, collected.size()));
        return collected.toByteArray();
      }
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
