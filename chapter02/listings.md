# Chapter 2 — TCP Streams and Message Framing

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1 (PDF page 41)

```text
byte[] b = new byte[4096];
int n = in.read(b); // Not necessarily a complete HTTP header.
```

## Listing 2.1 FrameReader.java — compiled on JDK 21; exercised indirectly by ServerTest and 15 more test classes (PDF page 43)

```text
import java.io.*;
import java.net.*;
import java.util.Arrays;
/** Connection-confined reader. Retains bytes read ahead across frames. */
final class FrameReader {
  interface Source { int read(byte[] b, long remainingNanos) throws IOException; }
  static final class TooLarge extends IOException {
    private static final long serialVersionUID = 1L;
  }
  private final Source source;
  private final byte[] buffer;
  private int pos, end;
  FrameReader(Source source, int capacity) {
    if (capacity <= 0) throw new IllegalArgumentException();
    this.source = source; buffer = new byte[capacity];
  }
  static FrameReader socket(Socket socket) throws IOException {
    InputStream in = socket.getInputStream();


       return new FrameReader((b, left) -> {
         long ms = 1 + (left - 1) / 1_000_000;
         socket.setSoTimeout((int)Math.min(Integer.MAX_VALUE, ms));
         return in.read(b);
       }, 4096);
     }
     private int next(long start, long budget) throws IOException {
       long left = budget - (System.nanoTime() - start);
       if (left <= 0) throw new SocketTimeoutException();
       if (pos == end) {
         int n = source.read(buffer, left);
         if (n == -1) return -1;
         if (n <= 0 || n > buffer.length) throw new IOException("Invalid source count");
         pos = 0; end = n;
       }
       if (System.nanoTime() - start >= budget) throw new SocketTimeoutException();
       return buffer[pos++] & 255;
     }
     /** Null: clean EOF before any byte; partial EOF is an error. */
     byte[] header(int limit, long budget) throws IOException {
       if (limit < 4 || budget <= 0) throw new IllegalArgumentException();
       byte[] frame = new byte[limit];
       long start = System.nanoTime();
       int tail = 0;
       for (int i = 0; i < limit; i++) {
         int b = next(start, budget);
         if (b == -1) {
           if (i == 0) return null;
           throw new EOFException("Incomplete header");
         }
         frame[i] = (byte)b;
         tail = (tail << 8) | b;
         if (tail == 0x0d0a0d0a) return Arrays.copyOf(frame, i + 1);
       }
       throw new TooLarge();
     }
     /** Lab only: bounded fixed-length body, not enabled in HTTP server. */
     byte[] body(int length, int limit, long budget) throws IOException {
       if (length < 0 || limit < 0 || length > limit || budget <= 0)
           throw new IllegalArgumentException();
       byte[] result = new byte[length];
       long start = System.nanoTime();
       for (int i = 0; i < length; i++) {
         int b = next(start, budget);
         if (b == -1) throw new EOFException("Incomplete body");
         result[i] = (byte)b;
       }
       return result;
     }
 }
```

## Listing 2.2 LoomServer.java — snapshot for this chapter; superseded in Chapter 4 (PDF page 45)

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
    try {
      byte[] header = FrameReader.socket(socket).header(LIMIT, BUDGET);
      if (header == null) return null;
      for (byte b : header) if (b < 0) return bad();
      return parse(new String(header, StandardCharsets.US_ASCII));
    } catch (FrameReader.TooLarge ex) {
      return new Reply(431, "Request Header Fields Too Large", "Header limit exceeded");
    } catch (EOFException ex) { return bad(); }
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
      if (headers.putIfAbsent(key.toLowerCase(Locale.ROOT), raw.strip()) != null) return bad();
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
       if (reply == null) return;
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

## Block 4 (PDF page 47)

```text
PASS 68 chunk sizes, read-ahead, two frames and body
PASS exact limit, oversize, partial EOF and body bounds
PASS elapsed budget check after source returns
```
