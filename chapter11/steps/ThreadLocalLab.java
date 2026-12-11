// Deliberately insufficient (first and third lines): a ThreadLocal belongs to the thread, not the
// request. Without cleanup it leaks to the next request on a pooled worker, and it does not follow
// work to another thread. RequestContext.within pairs every set with a restore in finally.
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ThreadLocalLab {
  static final ThreadLocal<String> USER = new ThreadLocal<>();

  public static void main(String[] args) throws Exception {
    try (ExecutorService worker = Executors.newSingleThreadExecutor()) {
      worker.submit(() -> USER.set("alice")).get(5, TimeUnit.SECONDS);
      String next = worker.submit(USER::get).get(5, TimeUnit.SECONDS);
      System.out.println("no cleanup:  the next request on that worker sees user = " + next);
      worker.submit(USER::remove).get(5, TimeUnit.SECONDS);

      worker.submit(() -> {
        USER.set("alice");
        try {
          return "handled for " + USER.get();
        } finally {
          USER.remove();
        }
      }).get(5, TimeUnit.SECONDS);
      next = worker.submit(USER::get).get(5, TimeUnit.SECONDS);
      System.out.println("with finally: the next request on that worker sees user = " + next);

      USER.set("alice");
      try {
        String inside = worker.submit(USER::get).get(5, TimeUnit.SECONDS);
        System.out.println("set on the submitting thread, read inside a pool task:  user = " + inside);
      } finally {
        USER.remove();
      }
    }
  }
}
