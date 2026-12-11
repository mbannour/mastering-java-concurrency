// Leaves undone: a bound on the line. newFixedThreadPool pairs four workers with an unbounded
// queue, so overload becomes latency, and every queued task holds an open socket that nothing
// in this program owns. Written for this edition from section 6.2; the book prints lines 22-29
// as Listing 6.1. Usage: Step2FixedPool [PORT]
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
public class Step2FixedPool {
  public static void main(String[] args) throws IOException {
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
    Router router = Router.defaults();
    ExecutorService pool = Executors.newFixedThreadPool(4);
    var counters = (ThreadPoolExecutor) pool;
    long accepted = 0;
    try (var listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress())) {
      System.out.println("Step2FixedPool listening on port " + listener.getLocalPort());
      while (true) {
        Socket socket = listener.accept();
        pool.execute(() -> {
          try (socket) {
            LoomServer.handle(socket, router);
          } catch (IOException e) {
            // one connection's failure stays with that connection
          }
        });
        if (++accepted % 8 == 0) {
          System.out.println("accepted " + accepted + ": "
              + counters.getActiveCount() + " being served, "
              + counters.getQueue().size() + " open sockets waiting");
        }
      }
    } finally { pool.shutdownNow(); }
  }
}
