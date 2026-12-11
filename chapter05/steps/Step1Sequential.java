// Leaves undone: everything this chapter adds. Version 0.4 as Part I left it, one thread for every
// client, so one silent client makes a health check wait for its two-second budget.
// Written for this edition as the chapter's starting point. Usage: Step1Sequential [PORT]
public class Step1Sequential {
  public static void main(String[] args) throws Exception {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    try (var server = new ManagedServer(port, Router.defaults())) {
      System.out.println("v0.4, one thread, listening on port " + server.port());
      server.run();
    }
  }
}
