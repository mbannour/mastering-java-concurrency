import java.util.UUID;
import java.util.Objects;
import java.util.concurrent.*;

public final class ContextServer {
  record Context(String requestId) {
    Context { Objects.requireNonNull(requestId); }
    static Context create() { return new Context(UUID.randomUUID().toString()); }
  }
  @FunctionalInterface interface Child {
    String call(Context context) throws Exception;
  }
  static Router routes(Child profile, Child activity) {
    var slots = new Semaphore(8);
    return new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200,"OK","UP"))
        .add("GET", "/context", r -> {
      if (!slots.tryAcquire())
          return HttpResponse.text(503,"Service Unavailable","Busy");
      var context = Context.create();
      try {
        var pair = RequestScope.fetch(
            () -> profile.call(context),
            () -> activity.call(context),
            Deadline.after(750, TimeUnit.MILLISECONDS));
        return HttpResponse.text(200,"OK",context.requestId()
            + " | " + pair.profile() + " | " + pair.activity());
      } catch (ExecutionException e) {
        return HttpResponse.text(502,"Bad Gateway","Dependency failed");
      } catch (TimeoutException e) {
        return HttpResponse.text(504,"Gateway Timeout","Timed out");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return HttpResponse.text(503,"Service Unavailable","Interrupted");
      } finally { slots.release(); }
    }).build();
  }
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    try (var server = new VirtualServer(port,
        routes(c -> "profile:" + c.requestId(),
        c -> "activity:" + c.requestId()), 128)) {
      System.out.println("ContextServer listening on " + server.port());
      server.run();


        }
    }
}
