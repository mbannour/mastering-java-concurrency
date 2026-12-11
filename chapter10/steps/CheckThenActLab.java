// Deliberately insufficient (first half): every call on the concurrent set is atomic, but the
// capacity rule lives in the pair size()-then-add(). SessionRegistry makes the pair one operation.
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class CheckThenActLab {
  static final int CAPACITY = 1;

  public static void main(String[] args) throws Exception {
    Set<String> sessions = ConcurrentHashMap.newKeySet();
    var bothChecked = new CyclicBarrier(2);
    runTwice(key -> {
      if (sessions.size() < CAPACITY) {
        bothChecked.await();
        sessions.add(key);
      }
      return null;
    });
    System.out.println("concurrent set, capacity 1, check then add: size " + sessions.size());

    var registry = new SessionRegistry(CAPACITY);
    var bothReady = new CyclicBarrier(2);
    List<SessionRegistry.Outcome> outcomes = runTwice(key -> {
      bothReady.await();
      return registry.open(key);
    });
    outcomes.sort(null);
    System.out.println("SessionRegistry, capacity 1: size " + registry.size() + ", outcomes " + outcomes);
  }

  interface Attempt<T> { T run(String key) throws Exception; }

  static <T> List<T> runTwice(Attempt<T> attempt) throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      Future<T> alice = executor.submit(() -> attempt.run("alice"));
      Future<T> bob = executor.submit(() -> attempt.run("bob"));
      var results = new ArrayList<T>();
      results.add(alice.get(5, TimeUnit.SECONDS));
      results.add(bob.get(5, TimeUnit.SECONDS));
      return results;
    }
  }
}
