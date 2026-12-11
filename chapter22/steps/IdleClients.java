// The experiment of section 5.2: open N connections that never send a byte and hold them until
// the server gives up on each one. Connections are opened in bursts of 25, because a faster
// client overruns the listen backlog of 50. Written for this edition. Usage: IdleClients [N] [PORT]
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;

public class IdleClients {
  public static void main(String[] args) throws Exception {
    int count = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    var sockets = new ArrayList<Socket>();
    long start = System.nanoTime();
    try {
      for (int i = 0; i < count; i++) {
        var socket = new Socket();
        sockets.add(socket);
        socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000);
        if (i % 25 == 24) Thread.sleep(10);
      }
      System.out.printf("opened %d silent connections in %.1f s%n",
          count, (System.nanoTime() - start) / 1e9);
      for (var socket : sockets) {
        socket.setSoTimeout(10_000);
        try { socket.getInputStream().readAllBytes(); }
        catch (IOException closedByServer) { /* a reset ends the wait as well */ }
      }
    } finally {
      for (var socket : sockets) socket.close();
    }
  }
}
