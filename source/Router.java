import java.util.*;
/**
 * Immutable routing table (Chapter 4) with the optional dispatch instrumentation of Chapter 10.
 * FINAL VERSION assembled for the revised edition: the Chapter 4 listing plus Builder.metrics(),
 * which the manuscript uses from Chapter 10 on but never lists. Author review required.
 */
final class Router {
  @FunctionalInterface interface Handler {
    HttpResponse handle(HttpRequest request);
  }
  private final Map<String, Map<String, Handler>> routes;
  private final RequestMetrics metrics;
  private Router(Map<String, Map<String, Handler>> source, RequestMetrics metrics) {
    var copy = new HashMap<String, Map<String, Handler>>();
    source.forEach((path, methods) -> copy.put(path, Map.copyOf(methods)));
    routes = Map.copyOf(copy);
    this.metrics = metrics;
  }
  static final class Builder {
    private final Map<String, Map<String, Handler>> routes = new HashMap<>();
    private RequestMetrics metrics;
    Builder add(String method, String path, Handler handler) {
      Objects.requireNonNull(handler);
      if (!HttpParser.token(method) || !path.matches("/[A-Za-z0-9/_-]*"))
        throw new IllegalArgumentException("Invalid route");
      if (routes.computeIfAbsent(path, k -> new HashMap<>())
          .putIfAbsent(method, handler) != null)
        throw new IllegalArgumentException("Duplicate route");
      return this;
    }
    /** Count every validated request that reaches dispatch, including 404 and 405. */
    Builder metrics(RequestMetrics metrics) {
      this.metrics = Objects.requireNonNull(metrics);
      return this;
    }
    Router build() { return new Router(routes, metrics); }
  }
  HttpResponse dispatch(HttpRequest request) {
    return metrics == null ? route(request) : metrics.track(this::route, request);
  }
  private HttpResponse route(HttpRequest request) {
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
