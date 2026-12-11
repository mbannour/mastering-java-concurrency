// Reconstructed for this edition from Chapter 25 (Listings 25.1 to 25.4 are lines 29-50, 82-89, 89-108 and 142-160); not printed in full in the book. Author review required.
// The manuscript calls this class WebContainer and prints only those four excerpts; its full source was not supplied.
// StepContainer was written around them and reuses the book's existing components for everything else:
// VirtualServer's connector, LoomServer.handle, Router with RequestMetrics, DispatchTelemetry, LiveConfig, RequestScope.
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
/**
 * LoomServer v1.0: one virtual thread per admitted connection, filters around every application
 * endpoint, one immutable context per request, bounded structured fan-out, and a drain that
 * waits before it insists.
 */
public final class StepContainer implements AutoCloseable {
  static final long CONNECTION_MILLIS = 10_000;
  private final Object guard = new Object();
  private final Set<Socket> active = new HashSet<>();
  private final ServerSocket listener;
  private final ExecutorService tasks;
  private final int capacity;
  private final Router router;
  private final RequestMetrics metrics = new RequestMetrics();
  final DispatchTelemetry telemetry;
  private final Semaphore scopes = new Semaphore(8);
  private boolean started, stopping, forced;
  private int rejected;

  interface Endpoint {
    HttpResponse handle(HttpRequest r, Context c);
  }
  interface Filter {
    HttpResponse handle(HttpRequest r, Context c, Endpoint next);
  }
  interface Child {
    String call(Context c) throws Exception;
  }
  record Context(String id, LiveConfig.Snapshot config,
      Deadline deadline) {}

  static Endpoint pipeline(Endpoint terminal, List<Filter> filters) {
    Endpoint result = terminal;
    for (Filter f : List.copyOf(filters).reversed()) {
      Endpoint next = result;
      result = (r,c) -> f.handle(r,c,next);
    }
    return result;
  }

  final LiveConfig config = LiveConfig.defaults();

  StepContainer(int port, int capacity, Child profile, Child activity, Consumer<String> log)
      throws IOException {
    if (capacity < 1) throw new IllegalArgumentException("capacity");
    Objects.requireNonNull(profile);
    Objects.requireNonNull(activity);
    this.capacity = capacity;
    telemetry = new DispatchTelemetry(log);
    Filter maintenance = (r, c, next) -> c.config().maintenance()
        ? HttpResponse.text(503, "Service Unavailable", "Maintenance")
        : next.handle(r, c);
    Endpoint health = (r, c) -> HttpResponse.text(200, "OK", "UP");
    Endpoint overview = pipeline((r, c) -> overview(c, profile, activity), List.of(maintenance));
    router = new Router.Builder().metrics(metrics)
        .add("GET", "/health", r -> application(health, r))
        .add("GET", "/overview", r -> application(overview, r))
        .add("GET", "/ready", r -> telemetry.readiness())
        .add("GET", "/metrics", r -> metrics.response())
        .build();
    listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
    tasks = Executors.newThreadPerTaskExecutor(Thread.ofVirtual()
        .name("loom-container-", 0).inheritInheritableThreadLocals(false).factory());
  }

  boolean stopping() { synchronized (guard) { return stopping; } }
  int rejected() { synchronized (guard) { return rejected; } }
  int activeConnections() { synchronized (guard) { return active.size(); } }
  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
    return tasks.awaitTermination(time, unit);
  }

  private HttpResponse application(Endpoint endpoint, HttpRequest request) {
    Deadline deadline = request.deadline() == null
        ? Deadline.after(750, TimeUnit.MILLISECONDS) : request.deadline();
    var context = new Context(UUID.randomUUID().toString(), config.snapshot(), deadline);
    return telemetry.track(r -> endpoint.handle(r, context), request);
  }

  private HttpResponse overview(Context c, Child profile, Child activity) {
    if (!scopes.tryAcquire())
        return HttpResponse.text(503,"Service Unavailable","Busy");
    try {
      var pair = RequestScope.fetch(
          () -> profile.call(c),
          () -> activity.call(c), c.deadline());
      return HttpResponse.text(200,"OK",c.id()+" | "
          +pair.profile()+" | "+pair.activity());
    } catch (ExecutionException e) {
      return HttpResponse.text(502, "Bad Gateway", "Dependency failed");
    } catch (TimeoutException e) {
      return HttpResponse.text(504, "Gateway Timeout", "Timed out");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    } finally { scopes.release(); }
  }

  int port() { return listener.getLocalPort(); }
  void run() throws IOException {
    synchronized (guard) {
      if (started || stopping) throw new IllegalStateException();
      started = true;
      telemetry.ready(true);
    }
    try {
      while (true) {
        Socket socket;
        try { socket = listener.accept(); }
        catch (SocketException e) { if (stopping()) return; throw e; }
        boolean handedOff = false;
        try {
          Deadline deadline = Deadline.after(CONNECTION_MILLIS, TimeUnit.MILLISECONDS);
          synchronized (guard) {
            if (stopping) return;
            if (active.size() >= capacity) { rejected++; continue; }
            active.add(socket);
            try {
              tasks.execute(() -> serve(socket, deadline));
              handedOff = true;
            } finally { if (!handedOff) active.remove(socket); }
          }
        } finally { if (!handedOff) socket.close(); }
      }
    } finally { beginDrain(); }
  }
  private void serve(Socket socket, Deadline deadline) {
    try (socket) {
      LoomServer.handle(socket, router, deadline, this::stopping);
    } catch (IOException ignored) { /* isolate transport failure */ }
    finally { synchronized (guard) { active.remove(socket); } }
  }
  void beginDrain() throws IOException {
    synchronized (guard) {
      if (stopping) return;
      stopping = true;
      telemetry.ready(false);
      try { listener.close(); }
      finally { tasks.shutdown(); }
    }
  }
  boolean shutdownGracefully(long graceMs, long forceMs)
      throws IOException, InterruptedException {
    beginDrain();
    if (tasks.awaitTermination(graceMs, TimeUnit.MILLISECONDS))
        return true;
    close();
    return tasks.awaitTermination(forceMs, TimeUnit.MILLISECONDS);
  }

  @Override public void close() throws IOException {
    synchronized (guard) {
      if (forced) return;
      forced = true; stopping = true;
      telemetry.ready(false);
      IOException failure = null;
      try { listener.close(); } catch (IOException e) { failure = e; }
      for (Socket s : active) {
        try { s.close(); }
        catch (IOException e) { if (failure == null) failure = e; else failure.addSuppressed(e); }
      }
      tasks.shutdownNow();
      if (failure != null) throw failure;
    }
  }
  public static void main(String[] args) throws Exception {
    int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
    try (var container = new StepContainer(port, args.length < 2 ? 128 : Integer.parseInt(args[1]),
        c -> "profile:" + c.id(), c -> "activity:" + c.id(), System.out::println)) {
      System.out.println("StepContainer listening on " + container.port());
      container.run();
    }
  }
}
