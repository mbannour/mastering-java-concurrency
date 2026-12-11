import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * LoomServer v0.1: a sequential server on loopback that gives a silent client two seconds.
 * Leaves undone: one read is taken for one request. Written for this edition.
 */
public class LoomServer {
  static final int MAX_REQUEST_BYTES = 4096;
  static final int READ_TIMEOUT_MILLIS = 2000;

  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;

    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(port, 50, loopback)) {
      System.out.println("LoomServer v0.1 listening on " + listener.getLocalSocketAddress());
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
    byte[] buffer = new byte[MAX_REQUEST_BYTES];
    int n;
    try {
      n = client.getInputStream().read(buffer);
    } catch (SocketTimeoutException e) {
      System.out.println(client.getRemoteSocketAddress() + "  (silent for 2 s)");
      respond(client, 408, "Request Timeout", "Request timeout\n");
      return;
    }
    if (n < 0) return;
    String text = new String(buffer, 0, n, StandardCharsets.US_ASCII);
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
