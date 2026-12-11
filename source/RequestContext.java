import java.util.Objects;
import java.util.function.Supplier;
final class RequestContext {
  private static final ThreadLocal<LiveConfig.Snapshot> LOCAL =
      new ThreadLocal<>();
  static LiveConfig.Snapshot current() { return LOCAL.get(); }
  static <T> T within(LiveConfig.Snapshot value, Supplier<T> action) {
    Objects.requireNonNull(value);
    Objects.requireNonNull(action);
    var previous = LOCAL.get();
    LOCAL.set(value);
    try { return action.get(); }
    finally {
      if (previous == null) LOCAL.remove();
      else LOCAL.set(previous);
    }
  }
}
