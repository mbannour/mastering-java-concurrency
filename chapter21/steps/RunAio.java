// Starts version 0.21 with room for a thousand idle clients (AioServer's main admits 128).
// Usage: RunAio [PORT]. Compiled against source/. Written for this edition.
import java.util.concurrent.TimeUnit;
public class RunAio {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    try (var server = new AioServer(port, 2, 2000, 5000)) {
      System.out.println("AIO loopback port " + server.port());
      server.start();
      while (!server.awaitTermination(1, TimeUnit.DAYS)) { }
    }
  }
}
