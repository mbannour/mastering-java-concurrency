// Reconstructed for this edition from Chapter 23 (Listing 23.2 is lines 9-25); not printed in full in the book. Author review required.
import java.util.concurrent.*;
public final class StructuredServer {
  static Router routes(Callable<String> profile, Callable<String> activity,
      int capacity, long timeoutMillis) {
    var slots = new Semaphore(capacity);
    return new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
        .add("GET", "/overview", r -> {
      if (!slots.tryAcquire())
           return HttpResponse.text(503,"Service Unavailable","Busy");
      try {
        var result = RequestScope.fetch(profile, activity,
             Deadline.after(timeoutMillis, TimeUnit.MILLISECONDS));
        return HttpResponse.text(200,"OK",
             result.profile() + " | " + result.activity());
      } catch (TimeoutException e) {
        return HttpResponse.text(504,"Gateway Timeout","Timed out");
      } catch (ExecutionException e) {
        return HttpResponse.text(502,"Bad Gateway","Dependency failed");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return HttpResponse.text(503,"Service Unavailable","Interrupted");
      } finally { slots.release(); }
    }).build();
  }
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    var router = routes(() -> { Thread.sleep(80); return "Profile"; },
        () -> { Thread.sleep(120); return "Activity"; }, 8, 750);
    try (var server = new VirtualServer(port, router, 128)) {
      System.out.println("StructuredServer listening on " + server.port());
      server.run();
    }
  }
}
