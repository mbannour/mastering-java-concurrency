// Starts version 0.20 with the chapter's one-second /work: two workers, four queue slots, six reservations.
// Usage: RunReactor [PORT]. Compiled against source/. Written for this edition.
public class RunReactor {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    try (var server = new ReactorServer(port, 128, 5000, 2, 4, () -> {
      Thread.sleep(1000);
      return "Work done";
    })) {
      System.out.println("Reactor loopback port " + server.port());
      server.run();
    }
  }
}
