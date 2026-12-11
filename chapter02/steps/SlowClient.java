import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * A client in no hurry: sends a valid request for /health one byte at a time, pausing after
 * each byte, stops as soon as the server has replied, and prints the first line of the reply.
 * Usage: SlowClient PAUSE_MILLIS [PORT]. Written for this edition.
 */
public class SlowClient {
  public static void main(String[] args) throws Exception {
    long pause = Long.parseLong(args[0]);
    int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
    byte[] request = "GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
    try (var socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
      socket.setSoTimeout(60_000);
      var in = socket.getInputStream();
      var out = socket.getOutputStream();
      System.out.println("connected, sending...");
      long start = System.nanoTime();
      int sent = 0;
      while (sent < request.length && in.available() == 0) {
        try {
          out.write(request[sent]);
          out.flush();
        } catch (IOException closedByServer) {
          break;
        }
        sent++;
        Thread.sleep(pause);
      }
      System.out.println("sent " + sent + " of " + request.length + " bytes, one every " + pause + " ms");
      String reply = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII)).readLine();
      System.out.printf("reply after %.1f s: %s%n", (System.nanoTime() - start) / 1e9, reply);
    }
  }
}
