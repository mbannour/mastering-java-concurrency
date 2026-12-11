import java.time.Duration;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;

  public class Preview25 {
    public static void main(String[] args) throws Exception {
      try (var scope = StructuredTaskScope.open(
          Joiner.<String>awaitAllSuccessfulOrThrow(),
          config -> config.withTimeout(Duration.ofSeconds(2)))) {
        var profile = scope.fork(() -> "Profile");
        var activity = scope.fork(() -> "Activity");
        scope.join();
        System.out.println(profile.get() + " | " + activity.get());
      }
    }
  }
