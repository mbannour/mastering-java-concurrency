// The same server and routes as Step1Blind, with every application dispatch wrapped by DispatchTelemetry:
// one JSON log line per dispatch on standard output, a bounded histogram at /telemetry, and /ready.
// Launcher written for this edition; the manuscript's ObservableServer was not supplied. Author review required.
// Usage: java Step2Observable [port]
import java.io.IOException;

public class Step2Observable {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    var telemetry = new DispatchTelemetry(System.out::println);
    var router = new Router.Builder()
        .add("GET", "/health", r -> HttpResponse.text(200, "OK", "UP"))
        .add("GET", "/ready", r -> telemetry.readiness())
        .add("GET", "/telemetry", r -> telemetry.report())
        .add("GET", "/fast", observed(telemetry, r -> HttpResponse.text(200, "OK", "fast")))
        .add("GET", "/slow", observed(telemetry, r -> Step1Blind.slowDependency()))
        .add("GET", "/buggy", observed(telemetry, r -> { throw new IllegalStateException("a bug in a handler"); }))
        .build();
    try (var server = new DeadlineServer(port, router, 4, 16, 2000, 10000)) {
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        telemetry.ready(false);
        try { server.shutdownGracefully(3, 2); }
        catch (IOException | InterruptedException e) { /* best effort */ }
      }));
      telemetry.ready(true);
      System.out.println("Step2Observable listening on port " + server.port());
      server.run();
    }
  }

  static Router.Handler observed(DispatchTelemetry telemetry, Router.Handler handler) {
    return request -> telemetry.track(handler, request);
  }
}
