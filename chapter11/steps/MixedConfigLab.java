// Deliberately insufficient (first half): two volatile fields are each visible at once, but a
// reader can take the edition from one publication and the maintenance flag from another.
// LiveConfig publishes the whole edition through one reference and refuses older versions.
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class MixedConfigLab {
  static final int READINGS = 1_000_000;

  static volatile String edition = "blue";
  static volatile boolean maintenance = false;

  public static void main(String[] args) throws InterruptedException {
    var stop = new AtomicBoolean();
    Thread writer = Thread.ofPlatform().start(() -> {
      while (!stop.get()) {
        edition = "green"; maintenance = true;
        edition = "blue"; maintenance = false;
      }
    });
    long mixed = 0;
    for (int i = 0; i < READINGS; i++) {
      String e = edition;
      boolean m = maintenance;
      if (e.equals("green") != m) mixed++;
    }
    stop.set(true);
    writer.join();
    System.out.println("two volatile fields:  " + mixed + " of " + READINGS + " readings mixed two editions");

    var live = new LiveConfig(edition(1));
    var stopReloads = new AtomicBoolean();
    Thread publisher = Thread.ofPlatform().start(() -> {
      for (long version = 2; !stopReloads.get(); version++) live.reload(edition(version));
    });
    long mixedSnapshots = 0, wentBack = 0, last = 0;
    for (int i = 0; i < READINGS; i++) {
      LiveConfig.Snapshot s = live.snapshot();
      if (s.name().equals("green") != s.maintenance()) mixedSnapshots++;
      if (s.version() < last) wentBack++;
      last = s.version();
    }
    stopReloads.set(true);
    publisher.join();
    System.out.println("one snapshot reference: " + mixedSnapshots + " mixed, " + wentBack
        + " went back to an older version");

    long current = live.snapshot().version();
    boolean accepted = live.reload(edition(current - 1));
    System.out.println("a late publisher offers version " + (current - 1) + " when the current is "
        + current + ": accepted = " + accepted);
  }

  static LiveConfig.Snapshot edition(long version) {
    boolean green = version % 2 == 0;
    return new LiveConfig.Snapshot(version, green ? "green" : "blue", green, Set.of("reports"));
  }
}
