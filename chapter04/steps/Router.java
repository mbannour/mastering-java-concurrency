import java.util.*;
/** Immutable routing table: configure with a builder, then freeze. Snapshot for Chapter 4; metrics() arrives in Chapter 10. */
final class Router {
  @FunctionalInterface interface Handler { HttpResponse handle(HttpRequest request); }

  private final Map<String, Map<String, Handler>> routes;
  private Router(Map<String, Map<String, Handler>> source) {
    var copy = new HashMap<String, Map<String, Handler>>();
    source.forEach((path, methods) -> copy.put(path, Map.copyOf(methods)));
    routes = Map.copyOf(copy);
  }
  static final class Builder {
    private final Map<String, Map<String, Handler>> routes = new HashMap<>();
    Builder add(String method, String path, Handler handler) {
      Objects.requireNonNull(handler);
      if (!HttpParser.token(method) || !path.matches("/[A-Za-z0-9/_-]*"))
        throw new IllegalArgumentException("Invalid route");
      if (routes.computeIfAbsent(path, k -> new HashMap<>())
          .putIfAbsent(method, handler) != null)
        throw new IllegalArgumentException("Duplicate route");
      return this;
    }
    Router build() { return new Router(routes); }
  }
  HttpResponse dispatch(HttpRequest request) {
    var methods = routes.get(request.target());
    if (methods == null) return HttpResponse.text(404, "Not Found", "Not found");
    var handler = methods.get(request.method());
    if (handler == null && request.method().equals("HEAD")) handler = methods.get("GET");
    if (handler != null) return handler.handle(request);
    var allowed = new TreeSet<>(methods.keySet());
    if (allowed.contains("GET")) allowed.add("HEAD");
    return new HttpResponse(405, "Method Not Allowed", new byte[0],
        "text/plain", String.join(", ", allowed));
  }
  static Router defaults() {
    return new Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("POST", "/echo", r -> new HttpResponse(200, "OK", r.body(),
            "application/octet-stream", ""))
        .build();
  }
}
