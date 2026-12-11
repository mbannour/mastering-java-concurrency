import java.time.Instant;
import java.util.concurrent.StructuredTaskScope;

public class Preview21 {
  public static void main(String[] args) throws Exception {
    try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
      var profile = scope.fork(() -> "Profile");
      var activity = scope.fork(() -> "Activity");
      scope.joinUntil(Instant.now().plusSeconds(2)).throwIfFailed();
      System.out.println(profile.get() + " | " + activity.get());
    }
  }
}
