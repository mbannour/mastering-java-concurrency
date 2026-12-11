import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * A record with an array component, built carelessly and then with defensive copies.
 * Compile it with HttpRequest.java. Written for this edition.
 */
public class CopyLab {
  /** Final fields, and no copies: the array stays shared with whoever else holds it. */
  record Careless(byte[] body) {}

  static String ascii(byte[] bytes) { return new String(bytes, StandardCharsets.US_ASCII); }

  public static void main(String[] args) {
    byte[] callers = "hello".getBytes(StandardCharsets.US_ASCII);
    var careless = new Careless(callers);
    callers[0] = 'j';
    System.out.println("careless record, after the caller changed its own array: " + ascii(careless.body()));
    careless.body()[0] = 'c';
    System.out.println("careless record, after a reader changed what it was given: " + ascii(careless.body()));

    byte[] body = "hello".getBytes(StandardCharsets.US_ASCII);
    Map<String, String> headers = new HashMap<>(Map.of("host", "localhost"));
    var request = new HttpRequest("POST", "/echo", headers, body, false);
    body[0] = 'j';
    request.body()[0] = 'c';
    System.out.println("HttpRequest, after the same two changes: " + ascii(request.body()));
    headers.put("host", "elsewhere");
    System.out.println("HttpRequest, after the caller changed its map: " + request.headers().get("host"));
    try {
      request.headers().put("host", "elsewhere");
      System.out.println("HttpRequest.headers().put: accepted");
    } catch (UnsupportedOperationException e) {
      System.out.println("HttpRequest.headers().put: UnsupportedOperationException");
    }
  }
}
