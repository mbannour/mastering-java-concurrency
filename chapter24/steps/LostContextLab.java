// Request A is handled, then request B; each starts a child task that reports which request it believes it
// belongs to. Lines one and three are the failures (a ThreadLocal does not cross threads; an
// InheritableThreadLocal is copied once, when a pooled worker is created); line four, the value passed as an
// argument, is the fix. Deterministic: every handoff is joined. Written for this edition.
import java.util.concurrent.*;

public class LostContextLab {
  static final ThreadLocal<String> LOCAL = new ThreadLocal<>();
  static final InheritableThreadLocal<String> INHERITED = new InheritableThreadLocal<>();

  static void line(String label, String seen) {
    System.out.printf("%-55s  request B's child sees %s%n", label, seen);
  }

  static String onOwnThread(ThreadLocal<String> local, String request) throws Exception {
    local.set(request);
    try {
      var child = new FutureTask<>(local::get);
      Thread.ofPlatform().start(child);
      return child.get();
    } finally { local.remove(); }
  }

  static String onPool(ExecutorService pool, ThreadLocal<String> local, String request) throws Exception {
    local.set(request);
    try { return pool.submit(local::get).get(); }
    finally { local.remove(); }
  }

  static String childOf(String requestId) { return requestId; }

  public static void main(String[] args) throws Exception {
    onOwnThread(LOCAL, "A");
    line("ThreadLocal, child on its own thread:", onOwnThread(LOCAL, "B"));

    onOwnThread(INHERITED, "A");
    line("InheritableThreadLocal, a new thread per task:", onOwnThread(INHERITED, "B"));

    try (var pool = Executors.newSingleThreadExecutor()) {
      onPool(pool, INHERITED, "A");
      line("InheritableThreadLocal, a pooled worker from request A:", onPool(pool, INHERITED, "B"));
    }

    try (var pool = Executors.newSingleThreadExecutor()) {
      pool.submit(() -> childOf("A")).get();
      line("passed as an argument, same pooled worker:", pool.submit(() -> childOf("B")).get());
    }
  }
}
