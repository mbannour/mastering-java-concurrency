import java.util.HashMap;
import java.util.Map;

/**
 * Hands a routing table to a server in three ways, then goes on configuring: it adds a new
 * path, /b, and adds POST to the existing path /a. No network. Written for this edition.
 */
public class FreezeLab {
  static final Router.Handler OK = r -> HttpResponse.text(200, "OK", "ok");

  /** The dispatch of Step 1, over whatever table the server was given. */
  static int status(Map<String, Map<String, Router.Handler>> table, String method, String path) {
    Map<String, Router.Handler> methods = table.get(path);
    if (methods == null) return 404;
    Router.Handler handler = methods.get(method);
    return handler == null ? 405 : handler.handle(request(method, path)).status();
  }

  static HttpRequest request(String method, String path) {
    return new HttpRequest(method, path, Map.of("host", "localhost"), new byte[0], false);
  }

  public static void main(String[] args) {
    Map<String, Map<String, Router.Handler>> table = new HashMap<>();
    table.computeIfAbsent("/a", p -> new HashMap<>()).put("GET", OK);
    var sameMap = table;
    var outerCopy = Map.copyOf(table);
    var builder = new Router.Builder().add("GET", "/a", OK);
    Router router = builder.build();

    table.computeIfAbsent("/b", p -> new HashMap<>()).put("GET", OK);
    table.get("/a").put("POST", OK);
    builder.add("GET", "/b", OK).add("POST", "/a", OK);

    System.out.printf("%-16sGET /b -> %d   POST /a -> %d%n", "same map:",
        status(sameMap, "GET", "/b"), status(sameMap, "POST", "/a"));
    System.out.printf("%-16sGET /b -> %d   POST /a -> %d%n", "outer copy:",
        status(outerCopy, "GET", "/b"), status(outerCopy, "POST", "/a"));
    System.out.printf("%-16sGET /b -> %d   POST /a -> %d%n", "Router.build():",
        router.dispatch(request("GET", "/b")).status(), router.dispatch(request("POST", "/a")).status());
    try {
      builder.add("GET", "/a", OK);
      System.out.println("registering GET /a twice: accepted");
    } catch (IllegalArgumentException e) {
      System.out.println("registering GET /a twice: " + e.getMessage());
    }
  }
}
