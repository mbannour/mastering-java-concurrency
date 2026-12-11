import java.util.concurrent.*;
// Reconstructed for this edition from Chapter 9 (Listing 9.2 is lines 12-36); not printed in full in the book. Author review required.
final class Dashboard implements AutoCloseable {
  private final AsyncWork profiles = new AsyncWork("loom-profile-", 2, 4, 2);
  private final AsyncWork activities = new AsyncWork("loom-activity-", 2, 4, 2);
  private final Callable<String> profile, activity;
  Dashboard() { this(() -> simulated("profile", 100), () -> simulated("activity", 150)); }
  Dashboard(Callable<String> p, Callable<String> a) { profile = p; activity = a; }
  private static String simulated(String s, long ms) throws InterruptedException {
    Thread.sleep(ms); return s;
  }
  CompletableFuture<String> aggregate(Deadline deadline) {
    var p = profiles.submit(deadline, profile);
    var a = activities.submit(deadline, activity);
    return p.thenCombine(a, (x,y) -> x + " / " + y);
  }
  HttpResponse handle(HttpRequest request) {
    // Use the connection budget if supplied; cap this endpoint at 750 ms.
    long start = System.nanoTime();
    Deadline parent = request.deadline();
    Deadline d = parent == null ? new Deadline(start,750_000_000L)
        : new Deadline(parent.start(), Math.min(parent.budget(),
        start - parent.start() + 750_000_000L));
    var result=aggregate(d);
    try {
      return HttpResponse.text(200,"OK",result.get(d.remaining(),TimeUnit.NANOSECONDS));
    } catch (TimeoutException e) {
      return HttpResponse.text(503,"Service Unavailable","Dashboard deadline exceeded");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503,"Service Unavailable","Interrupted");
    } catch (ExecutionException | CancellationException e) {
      return HttpResponse.text(503,"Service Unavailable","Dependency unavailable");
    }
  }
  @Override public void close() { profiles.close(); activities.close(); }
}
