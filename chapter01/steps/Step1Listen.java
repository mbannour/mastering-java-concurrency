import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/** Step 1: open a door, wait for one visitor, say who it was. */
public class Step1Listen {
  public static void main(String[] args) throws Exception {
    InetAddress loopback = InetAddress.getLoopbackAddress();
    try (var listener = new ServerSocket(8080, 50, loopback)) {
      System.out.println("Listening on " + listener.getLocalSocketAddress());
      try (Socket client = listener.accept()) {
        System.out.println("Connected: " + client.getRemoteSocketAddress());
      }
    }
    System.out.println("Done.");
  }
}
