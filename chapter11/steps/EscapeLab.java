// Deliberately broken, on one thread: an object handed out before its constructor finishes, and a
// "final" record component that still changes because it holds the caller's mutable set.
// Set.copyOf is the repair for the second; finishing construction before publishing, the first.
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

public class EscapeLab {
  static final class Announced {
    final int limit;

    Announced(Consumer<Announced> listener) {
      listener.accept(this);
      limit = 64;
    }
  }

  record SharedFeatures(Set<String> features) {}

  record CopiedFeatures(Set<String> features) {
    CopiedFeatures { features = Set.copyOf(features); }
  }

  public static void main(String[] args) {
    Announced[] seen = new Announced[1];
    new Announced(early -> {
      seen[0] = early;
      System.out.println("a listener called from the constructor read the final field limit = " + early.limit);
    });
    System.out.println("after the constructor returned, limit = " + seen[0].limit);

    var callerSet = new HashSet<>(Set.of("search"));
    var shared = new SharedFeatures(callerSet);
    var copied = new CopiedFeatures(callerSet);
    callerSet.add("experimental");
    System.out.println("record holding the caller's set, after the caller adds to it: "
        + new TreeSet<>(shared.features()));
    System.out.println("record holding Set.copyOf:  " + new TreeSet<>(copied.features()));
  }
}
