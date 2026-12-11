# Chapter 1 — Building the First Web Server

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 33)

```text
GET /hello HTTP/1.1
Host: localhost:8080
Connection: close
```

## Listing 1.1 LoomServer.java — snapshot for this chapter; superseded in Chapter 4 (PDF page 33)

```text
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class LoomServer {
  static final int LIMIT = 8192;
  static final long BUDGET = 2_000_000_000L;
  record Reply(int status, String reason, String body) {}
  static Reply bad() { return new Reply(400, "Bad Request", "Bad request"); }
  static Reply read(Socket socket) throws IOException {
    var in = new BufferedInputStream(socket.getInputStream());
    var bytes = new ByteArrayOutputStream();
    long start = System.nanoTime();
    int tail = 0;
    while (bytes.size() < LIMIT) {
      long left = BUDGET - (System.nanoTime() - start);
      if (left <= 0) throw new SocketTimeoutException();
      socket.setSoTimeout((int)Math.max(1, (left + 999_999)/1_000_000));
      int b = in.read();
      if (b < 0) return bad();
      bytes.write(b);
      tail = (tail << 8) | b;
      if (tail == 0x0d0a0d0a) return parse(bytes.toString(StandardCharsets.US_ASCII));
    }
    return new Reply(431, "Request Header Fields Too Large", "Header limit exceeded");
  }
  static Reply parse(String text) {
    // Intentionally restricted ASCII grammar, no request bodies.
    String[] lines = text.substring(0, text.length()-4).split("\r\n", -1);
    String[] request = lines[0].split(" ", -1);
    if (request.length != 3 || !request[2].equals("HTTP/1.1")
        || !request[0].matches("[A-Z]+")
        || !request[1].matches("/[A-Za-z0-9/_-]*")) return bad();
    Map<String,String> headers = new HashMap<>();
    for (int i=1; i<lines.length; i++) {
      int colon = lines[i].indexOf(':');
      if (colon < 1) return bad();
      String key = lines[i].substring(0,colon);
      String raw = lines[i].substring(colon+1);
      if (!key.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+")
          || !raw.matches("[\\x20-\\x7e\\t]*")) return bad();
      if (headers.putIfAbsent(key.toLowerCase(Locale.ROOT), raw.strip()) != null) return
          bad();
    }


       String host = headers.get("host");
       if (host == null || !host.matches("[A-Za-z0-9.-]+(:[0-9]{1,5})?")) return bad();
       if (headers.containsKey("transfer-encoding") ||
            !headers.getOrDefault("content-length", "0").equals("0")) return bad();
       if (!request[0].equals("GET")) return new Reply(405,"Method Not Allowed","GET only");
       return switch (request[1]) {
          case "/hello" -> new Reply(200,"OK","Hello World");
          case "/health" -> new Reply(200,"OK","UP");
          default -> new Reply(404,"Not Found","Not found");
       };
     }
     static void handle(Socket socket) throws IOException {
       Reply reply;
       try { reply = read(socket); }
       catch (SocketTimeoutException ex) { reply = new Reply(408,"Request Timeout","Request timeout"); }
       byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
       String head = "HTTP/1.1 " + reply.status() + " " + reply.reason() + "\r\n"
           + "Content-Type: text/plain; charset=utf-8\r\n"
           + "Content-Length: " + body.length + "\r\n"
           + (reply.status()==405 ? "Allow: GET\r\n" : "")
           + "Connection: close\r\n\r\n";
       var out = socket.getOutputStream();
       out.write(head.getBytes(StandardCharsets.US_ASCII));
       out.write(body);
       out.flush();
     }
     // The calling thread owns the entire accept/handle loop.
     static void serve(ServerSocket listener) throws IOException {
       while (!listener.isClosed()) {
         try (Socket client = listener.accept()) {
           try { handle(client); }
           catch (IOException ex) { /* isolate a failed client */ }
         } catch (SocketException ex) {
           if (!listener.isClosed()) throw ex;
         }
       }
     }
     public static void main(String[] args) throws IOException {
       int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
       try (var listener = new ServerSocket()) {
         listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),port));
         System.out.println("LoomServer listening on " + listener.getLocalSocketAddress());
         serve(listener);
       }
     }
 }
```

## Block 3 (PDF page 35)

```text
javac --release 21 -d build src/*.java
java -cp build LoomServer 8080
# In another terminal:
curl -i http://localhost:8080/hello
bash run-tests.sh

PASS routing, framing, method, Host, body rejection, header limit (9 cases)
PASS split request writes


PASS incomplete request timeout
PASS service recovery after timeout
PASS listener closure
openjdk version "21.0.12.1" 2026-08-18
OpenJDK Runtime Environment (build 21.0.12.1+1-1-deb13u1-Debian)
OpenJDK 64-Bit Server VM (build 21.0.12.1+1-1-deb13u1-Debian, mixed mode, sharing)
```
