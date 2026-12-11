// Reconstructed for this edition from Chapter 22; not printed in full in the book. Author review required.
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
/** Exploratory task experiment, not an HTTP capacity benchmark. */
public final class VirtualThreadLab {
  record Result(long nanos, int completed, int peak) {}
  static Result trial(boolean virtual, int count, int workers, long millis) throws Exception {
    try (var executor = virtual ? Executors.newVirtualThreadPerTaskExecutor()
        : Executors.newFixedThreadPool(workers)) {
      var active = new AtomicInteger(); var peak = new AtomicInteger();
      var futures = new ArrayList<Future<Integer>>();
      long start = System.nanoTime();
      for (int i=0; i<count; i++) futures.add(executor.submit(() -> {
        if (Thread.currentThread().isVirtual() != virtual) throw new AssertionError();
        int a = active.incrementAndGet(); peak.accumulateAndGet(a, Math::max);
        try { Thread.sleep(millis); return 1; }
        finally { active.decrementAndGet(); }
      }));
      int total=0;
      for (var f : futures) total += f.get(10, TimeUnit.SECONDS);
      if (total != count || active.get()!=0) throw new AssertionError();
      return new Result(System.nanoTime()-start,total,peak.get());
    }
  }
  public static void main(String[] args) throws Exception {
    System.out.println("model,trial,tasks,delay_ms,elapsed_ms,peak_active");
    trial(false,32,8,20); trial(true,32,8,20);
    for (int i=1;i<=3;i++) for (boolean v : new boolean[]{false,true}) {
      var r=trial(v,128,8,40);
      System.out.printf(Locale.ROOT,"%s,%d,%d,40,%.3f,%d%n",v?"virtual":"platform_pool_8",
          i,r.completed(),r.nanos()/1e6,r.peak());
    }
  }
}
