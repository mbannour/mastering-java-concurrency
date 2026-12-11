import java.util.HashSet;
import java.util.Set;
// Lines 12–23 are Listing 10.5; the rest was reconstructed for this edition. Author review required.
final class SessionRegistry {
  enum Outcome { CREATED, EXISTS, FULL }
  private final int capacity;
  private final Set<String> keys = new HashSet<>();
  SessionRegistry(int capacity) {
    if (capacity <= 0) throw new IllegalArgumentException();
    this.capacity = capacity;
  }
  synchronized Outcome open(String key) {
    validate(key);
    if (keys.contains(key)) return Outcome.EXISTS;
    if (keys.size() >= capacity) return Outcome.FULL;
    keys.add(key);
    return Outcome.CREATED;
  }
  synchronized boolean close(String key) {
    validate(key);
    return keys.remove(key);
  }
  synchronized int size() { return keys.size(); }
  static void validate(String key) {
    if (key == null || !key.matches("[A-Za-z0-9_-]{1,64}"))
      throw new IllegalArgumentException("Invalid session key");
  }
  HttpResponse handle(HttpRequest request, boolean opening) {
    String key = request.headers().get("x-session-key");
    try {
      if (!opening) return close(key)
          ? HttpResponse.text(200, "OK", "Closed")
          : HttpResponse.text(404, "Not Found", "Unknown key");
      return switch (open(key)) {
        case CREATED -> HttpResponse.text(201, "Created", "Created");
        case EXISTS -> HttpResponse.text(200, "OK", "Already registered");
        case FULL -> HttpResponse.text(503, "Service Unavailable", "Registry full");
      };
    } catch (IllegalArgumentException e) {
      return HttpResponse.text(400, "Bad Request", "Invalid session key");
    }
  }
}
