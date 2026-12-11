import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Step 3: reading, parsing and choosing a reply are separated, and what passes between them
 * is a value: an HttpRequest in, an HttpResponse out.
 * Leaves undone: the only limit inside a header is the size of the whole, and bodies are not
 * read. Compile it with FrameReader, HttpRequest and HttpResponse. Written for this edition.
 */
public class Step3Messages {
  static final int MAX_HEADER_BYTES = 8192;
  static final long HEADER_BUDGET_NANOS = 2_000_000_000L;

  /** The parser's way of saying no: the status to answer with. */
  static final class Refused extends IOException {
    private static final long serialVersionUID = 1L;
    final int status;

    Refused(int status) {
      this.status = status;
    }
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
    FrameReader reader = FrameReader.socket(client);
    OutputStream out = client.getOutputStream();
    HttpRequest request;
    try {
      byte[] header = reader.header(MAX_HEADER_BYTES, HEADER_BUDGET_NANOS);
      if (header == null) return;
      request = parse(header);
    } catch (Refused e) {
      error(e.status).write(out, false, false);
      return;
    } catch (FrameReader.TooLarge e) {
      error(431).write(out, false, false);
      return;
    } catch (EOFException e) {
      error(400).write(out, false, false);
      return;
    } catch (SocketTimeoutException e) {
      error(408).write(out, false, false);
      return;
    }
    System.out.println(client.getRemoteSocketAddress() + "  "
        + request.method() + " " + request.target());
    dispatch(request).write(out, false, false);
  }

  /** The checks of Step 2, with no socket in sight: bytes in, a request or a refusal out. */
  static HttpRequest parse(byte[] header) throws Refused {
    for (byte b : header) {
      if (b < 0) throw new Refused(400);
    }
    String text = new String(header, StandardCharsets.US_ASCII);
    String[] lines = text.substring(0, text.length() - 4).split("\r\n", -1);
    String[] parts = lines[0].split(" ", -1);
    if (parts.length != 3 || !parts[2].equals("HTTP/1.1")) throw new Refused(400);
    Map<String, String> fields = new HashMap<>();
    for (int i = 1; i < lines.length; i++) {
      int colon = lines[i].indexOf(':');
      if (colon < 1) throw new Refused(400);
      String name = lines[i].substring(0, colon);
      String value = lines[i].substring(colon + 1);
      if (!name.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+")) throw new Refused(400);
      if (!value.matches("[\\x20-\\x7e\\t]*")) throw new Refused(400);
      String key = name.toLowerCase(Locale.ROOT);
      if (fields.putIfAbsent(key, value.strip()) != null) throw new Refused(400);
    }
    String host = fields.get("host");
    if (host == null || !host.matches("[A-Za-z0-9.-]+(:[0-9]{1,5})?")) throw new Refused(400);
    return new HttpRequest(parts[0], parts[1], fields, new byte[0], false);
  }

  /** A request value in, a response value out. Never touches the socket either. */
  static HttpResponse dispatch(HttpRequest request) {
    if (!request.method().equals("GET")) {
      return new HttpResponse(405, "Method Not Allowed", new byte[0],
          "text/plain", "GET");
    }
    return switch (request.target()) {
      case "/hello" -> HttpResponse.text(200, "OK", "Hello World");
      case "/health" -> HttpResponse.text(200, "OK", "UP");
      default -> HttpResponse.text(404, "Not Found", "Not found");
    };
  }

  static HttpResponse error(int status) {
    String reason = switch (status) {
      case 408 -> "Request Timeout";
      case 431 -> "Request Header Fields Too Large";
      default -> "Bad Request";
    };
    return HttpResponse.text(status, reason, "");
  }
}
