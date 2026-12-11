import java.util.Set;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

final class LiveConfig {
  record Snapshot(long version, String name,
      boolean maintenance, Set<String> features) {
    Snapshot {
      if (version < 1 || name == null || name.isBlank())
          throw new IllegalArgumentException("invalid config");
      features = Set.copyOf(features);
    }
    String describe() {
      return version + ":" + name + ":" + maintenance + ":"
          + String.join(",", new java.util.TreeSet<>(features));
    }
  }
  private final AtomicReference<Snapshot> current;
  LiveConfig(Snapshot initial) {
    current = new AtomicReference<>(Objects.requireNonNull(initial));
  }
  Snapshot snapshot() { return current.get(); }
  boolean reload(Snapshot next) {
    Objects.requireNonNull(next);
    for (;;) {
      Snapshot old = current.get();
      if (next.version() <= old.version()) return false;
      if (current.compareAndSet(old, next)) return true;


      }
    }
    static LiveConfig defaults() {
      return new LiveConfig(new Snapshot(1, "LoomServer", false,
          Set.of("search", "reports")));
    }
}
