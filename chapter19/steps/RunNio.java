// Starts version 0.19 with room for a thousand idle clients (NioServer's main admits 128).
// Usage: RunNio [PORT]. Compiled against source/. Written for this edition.
public class RunNio {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    try (var server = new NioServer(port, 2000, 5000)) {
      System.out.println("NIO loopback port " + server.port());
      server.run();
    }
  }
}
