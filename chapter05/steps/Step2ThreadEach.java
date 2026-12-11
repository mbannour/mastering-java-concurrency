// Leaves undone: a limit on threads, a record of open sockets, and any way to stop.
// Every accepted connection gets a new platform thread of its own.
// Written for this edition from section 5.1; the book prints lines 18-27 as Listing 5.1.
// Usage: Step2ThreadEach [PORT]
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

public class Step2ThreadEach {
  public static void main(String[] args) throws IOException {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    Router router = Router.defaults();
    long accepted = 0;
    try (var listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress())) {
      System.out.println("Step2ThreadEach listening on port " + listener.getLocalPort());
      // Thread.activeCount() counts this thread group: main plus every connection thread.
      while (true) {
        Socket socket = listener.accept();
        Thread.ofPlatform().name("connection-" + accepted).start(() -> {
          try (socket) {
            LoomServer.handle(socket, router);
          } catch (IOException e) {
            // one connection's failure stays with that connection
          }
        });
        accepted++;
        if (accepted % 250 == 0) {
          System.out.println("accepted " + accepted + " connections, live threads: "
              + Thread.activeCount());
        }
      }
    }
  }
}
