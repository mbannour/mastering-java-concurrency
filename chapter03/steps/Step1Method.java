import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Step 1: all three words of the request line matter: method, target and version.
 * Leaves undone: nothing after the first line is checked. Written for this edition.
 */
public class Step1Method {
  static final int MAX_HEADER_BYTES = 8192;
  static final long HEADER_BUDGET_NANOS = 2_000_000_000L;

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
    FrameReader reader = FrameReader.socket(client);
    byte[] header;
    try {
      header = reader.header(MAX_HEADER_BYTES, HEADER_BUDGET_NANOS);
    } catch (SocketTimeoutException e) {
      respond(client, 408, "Request Timeout", "", "Request timeout\n");
      return;
    } catch (FrameReader.TooLarge e) {
      respond(client, 431, "Request Header Fields Too Large", "", "Header too large\n");
      return;
    } catch (EOFException e) {
      respond(client, 400, "Bad Request", "", "Incomplete request\n");
      return;
    }
    if (header == null) return;
    String text = new String(header, StandardCharsets.US_ASCII);
    String requestLine = text.lines().findFirst().orElse("");
    System.out.println(client.getRemoteSocketAddress() + "  " + requestLine);

    String[] parts = requestLine.split(" ", -1);
    if (parts.length != 3 || !parts[2].equals("HTTP/1.1")) {
      respond(client, 400, "Bad Request", "", "Bad request\n");
      return;
    }
    if (!parts[0].equals("GET")) {
      respond(client, 405, "Method Not Allowed", "Allow: GET\r\n", "GET only\n");
      return;
    }
    switch (parts[1]) {
      case "/hello" -> respond(client, 200, "OK", "", "Hello World\n");
      case "/health" -> respond(client, 200, "OK", "", "UP\n");
      default -> respond(client, 404, "Not Found", "", "Not found\n");
    }
  }

  static void respond(Socket client, int status, String reason,
      String extraFields, String text) throws IOException {
    byte[] body = text.getBytes(StandardCharsets.UTF_8);
    String head = "HTTP/1.1 " + status + " " + reason + "\r\n"
        + "Content-Type: text/plain; charset=utf-8\r\n"
        + "Content-Length: " + body.length + "\r\n"
        + extraFields
        + "Connection: close\r\n"
        + "\r\n";
    OutputStream out = client.getOutputStream();
    out.write(head.getBytes(StandardCharsets.US_ASCII));
    out.write(body);
    out.flush();
  }
}
