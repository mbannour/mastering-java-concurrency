// Records four dispatches with the custom loomserver.Dispatch event enabled, writes the recording to a
// temporary directory, reads it back from disk and deletes it. Stands in for the manuscript's
// ObservabilityLab, which was not supplied. Written for this edition from Chapter 18. Author review required.
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

public class JfrLab {
  public static void main(String[] args) throws Exception {
    var router = new Router.Builder()
        .add("GET", "/hello", r -> HttpResponse.text(200, "OK", "Hello World"))
        .add("GET", "/busy", r -> HttpResponse.text(503, "Service Unavailable", "Busy"))
        .add("GET", "/broken", r -> { throw new IllegalStateException("injected failure"); })
        .build();
    var logLines = new ArrayList<String>();
    var telemetry = new DispatchTelemetry(logLines::add);
    var directory = Files.createTempDirectory("jfrlab");
    var file = directory.resolve("dispatch.jfr");
    try {
      try (var recording = new Recording(Configuration.getConfiguration("default"))) {
        recording.enable(DispatchTelemetry.DispatchEvent.class);
        recording.start();
        for (String path : new String[]{"/hello", "/missing", "/busy", "/broken"}) {
          var request = new HttpRequest("GET", path, Map.of(), new byte[0], false);
          try { telemetry.track(router::dispatch, request); }
          catch (IllegalStateException expected) { /* the handler's bug; recorded as 500 */ }
        }
        recording.stop();
        recording.dump(file);
      }
      System.out.println("recording written: " + file.getFileName() + ", " + Files.size(file) / 1024 + " KB");
      var dispatches = RecordingFile.readAllEvents(file).stream()
          .filter(event -> event.getEventType().getName().equals("loomserver.Dispatch"))
          .sorted(Comparator.comparingLong(event -> event.getLong("requestId")))
          .toList();
      for (RecordedEvent event : dispatches) {
        System.out.println("  loomserver.Dispatch  requestId=" + event.getLong("requestId")
            + "  status=" + event.getInt("status") + "  thread=" + event.getThread().getJavaName());
      }
      var s = telemetry.snapshot();
      System.out.println("log lines written: " + logLines.size() + "; histogram completed=" + s.completed()
          + " failed=" + s.failed());
    } finally {
      Files.deleteIfExists(file);
      Files.deleteIfExists(directory);
    }
  }
}
