import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.*;

  record Context(String requestId) {
    Context { Objects.requireNonNull(requestId); }
    static Context create() { return new Context(UUID.randomUUID().toString()); }
  }
