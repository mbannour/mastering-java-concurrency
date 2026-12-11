// Recording harness for scripts/record-chapter10.sh to record-chapter14.sh, written for this edition.
// It serves the Part III routes of Appendix G's ResourceRoutes (/config, /metrics, /session/open|close,
// /cached-report, /cache-stats, /slot-work, /slot-stats, /gate-work, /gate-stats) with the same
// classes, through LoomServer.handle with one virtual thread per connection and a ten-second
// connection deadline. The recording scripts use `java LoomServer` instead as soon as ResourceRoutes
// is part of source/. Author review required.
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

public final class Part3Server {
  public static void main(String[] args) throws IOException {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    Router router = routes(new RequestMetrics(), new SessionRegistry(64), LiveConfig.defaults());
    try (var listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress())) {
      System.out.println("LoomServer listening on port " + listener.getLocalPort());
      while (true) {
        Socket socket = listener.accept();
        Thread.ofVirtual().start(() -> serve(socket, router));
      }
    }
  }

  static void serve(Socket socket, Router router) {
    try (socket) {
      LoomServer.handle(socket, router, Deadline.after(10, TimeUnit.SECONDS), () -> false);
    } catch (IOException e) {
      // a client that goes away affects only its own connection
    }
  }

  static Router routes(RequestMetrics metrics, SessionRegistry sessions, LiveConfig config) {
    var cached = new CacheRoutes();
    var locks = new LockRoutes();
    var gate = new AdmissionGate(2);
    return new Router.Builder().metrics(metrics)
        .add("GET", "/config", r -> RequestContext.within(config.snapshot(),
            () -> HttpResponse.text(200, "OK", RequestContext.current().describe())))
        .add("GET", "/metrics", r -> metrics.response())
        .add("POST", "/session/open", r -> sessions.handle(r, true))
        .add("POST", "/session/close", r -> sessions.handle(r, false))
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/cached-report", r -> cached.report(r, config.snapshot()))
        .add("GET", "/cache-stats", r -> cached.stats())
        .add("GET", "/slot-work", locks::work)
        .add("GET", "/slot-stats", r -> locks.stats())
        .add("GET", "/gate-work", r -> gateWork(gate))
        .add("GET", "/gate-stats", r -> HttpResponse.text(200, "OK", "available=" + gate.available()))
        .build();
  }

  static HttpResponse gateWork(AdmissionGate gate) {
    try {
      if (!gate.acquire(Deadline.after(200, TimeUnit.MILLISECONDS)))
        return HttpResponse.text(503, "Service Unavailable", "Gate unavailable");
      try {
        Thread.sleep(100);
        return HttpResponse.text(200, "OK", "Gate processed");
      } finally { gate.release(); }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return HttpResponse.text(503, "Service Unavailable", "Interrupted");
    }
  }
}
