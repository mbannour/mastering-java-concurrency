import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
/**
 * Shared TCP helpers used by the later test classes, plus a protocol regression for v0.4.
 * RECONSTRUCTED for the revised edition: the manuscript calls ServerTest.connect and
 * ServerTest.status but never lists the class. Author review required.
 */
public class ServerTest {
  static Socket connect(int port) throws IOException {
    var s = new Socket();
    s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 3000);
    s.setSoTimeout(8000);
    return s;
  }
  static String exchange(int port, String request) throws IOException {
    try (var s = connect(port)) {
      s.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
      return new String(s.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
    }
  }
  static void status(int port, String request, int expected) throws IOException {
    String r = exchange(port, request);
    if (!r.startsWith("HTTP/1.1 " + expected + " "))
      throw new AssertionError("expected " + expected + ", got: " +
          r.lines().findFirst().orElse("<no response>"));
  }
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  @SuppressWarnings("try")
  public static void main(String[] args) throws Exception {
    try (var server = new ManagedServer(0, Router.defaults())) {
      var loop = new FutureTask<Void>(() -> { server.run(); return null; });
      Thread.ofPlatform().daemon().start(loop);
      int p = server.port();
      String host = "Host: localhost\r\n";
      check(exchange(p, "GET /hello HTTP/1.1\r\n" + host + "\r\n").endsWith("\r\n\r\nHello World"), "hello");
      status(p, "GET /health HTTP/1.1\r\n" + host + "\r\n", 200);
      status(p, "GET /missing HTTP/1.1\r\n" + host + "\r\n", 404);
      String notAllowed = exchange(p, "POST /hello HTTP/1.1\r\n" + host + "\r\n");
      check(notAllowed.startsWith("HTTP/1.1 405 ") && notAllowed.contains("Allow: GET, HEAD\r\n"), "405 with Allow");
      status(p, "GET /hello HTTP/1.1\r\n\r\n", 400);
      status(p, "GET /hello HTTP/1.1\r\n" + host + "Transfer-Encoding: chunked\r\n\r\n", 400);
      status(p, "GET /hello HTTP/1.1\r\n" + host + "Content-Length: 99999999999\r\n\r\n", 413);
      status(p, "GET /hello HTTP/1.1\r\n" + host + "X: " + "a".repeat(9000) + "\r\n\r\n", 431);
      System.out.println("PASS v0.4 routing, 404, 405 with Allow, Host, transfer-coding, length and header limits");
      String head = exchange(p, "HEAD /hello HTTP/1.1\r\n" + host + "\r\n");
      check(head.contains("Content-Length: 11\r\n") && head.endsWith("\r\n\r\n"), "HEAD");
      String echo = exchange(p, "POST /echo HTTP/1.1\r\n" + host + "Content-Length: 5\r\n\r\nhello");
      check(echo.startsWith("HTTP/1.1 200 ") && echo.endsWith("\r\n\r\nhello"), "echo");
      String two = exchange(p, "GET /health HTTP/1.1\r\n" + host + "Connection: keep-alive\r\n\r\n"
          + "GET /hello HTTP/1.1\r\n" + host + "\r\n");
      check(two.contains("Connection: keep-alive") && two.contains("UP") && two.endsWith("Hello World"), "pipelined pair");
      System.out.println("PASS v0.4 HEAD, fixed-length echo and pipelined keep-alive pair");
      try (var slow = connect(p)) {
        slow.getOutputStream().write("GET /hello HTTP/1.1\r\n".getBytes(StandardCharsets.US_ASCII));
        String r = new String(slow.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
        check(r.startsWith("HTTP/1.1 408 "), "408 after header budget");
      }
      status(p, "GET /health HTTP/1.1\r\n" + host + "\r\n", 200);
      System.out.println("PASS v0.4 incomplete header times out with 408 and the server recovers");
      server.close();
      loop.get(5, TimeUnit.SECONDS);
    }
    System.out.println("PASS v0.4 listener closure ends the run loop");
  }
}
