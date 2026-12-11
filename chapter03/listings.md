# Chapter 3 — HTTP Parsing and Protocol Limits

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
 POST /echo HTTP/1.1          CRLF      Host: x     CRLF      Content-Length: 5         CRLF CRLF        café


                                                                        header ends here; 5 body octets follow

        "café".length() is 4 UTF-16 code units. The wire carries 5 octets because é encodes
                       as two in UTF-8, and Content-Length counts octets.
```

## Listing 3.1 HttpRequest.java — snapshot for this chapter; superseded in Chapter 9 (PDF page 50)

```text
import java.util.Map;
record HttpRequest(String method, String target,
    Map<String,String> headers, byte[] body,
    boolean keepAlive) {
  HttpRequest {
    headers = Map.copyOf(headers);
    body = body.clone();
  }
  @Override public byte[] body() { return body.clone(); }
}
```

## Listing 3.2 HttpResponse.java — compiled on JDK 21; exercised by LifecycleTest and 6 more (PDF page 50)

```text
import java.io.*;
import java.nio.charset.StandardCharsets;
record HttpResponse(int status, String reason, byte[] body,
    String contentType, String allow) {
  HttpResponse { body = body.clone(); }
  @Override public byte[] body() { return body.clone(); }
  static HttpResponse text(int status, String reason, String text) {
    return new HttpResponse(status, reason,
        text.getBytes(StandardCharsets.UTF_8),
        "text/plain; charset=utf-8", "");
  }
  void write(OutputStream out, boolean keep, boolean head)
      throws IOException {
    String fields = "HTTP/1.1 " + status + " " + reason + "\r\n"
        + "Content-Type: " + contentType + "\r\n"
        + "Content-Length: " + body.length + "\r\n"
        + (allow.isEmpty() ? "" : "Allow: " + allow + "\r\n")
        + "Connection: " + (keep ? "keep-alive" : "close") + "\r\n\r\n";
    out.write(fields.getBytes(StandardCharsets.US_ASCII));
    if (!head) out.write(body);
    out.flush();


    }
}
```

## Listing 3.3 HttpParser.java — compiled on JDK 21 together with the deadline overload of section 7.7 (see Appendix G) (PDF page 51)

```text
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class HttpParser {
  static final int HEADER_LIMIT = 8192, LINE_LIMIT = 4096,
      TARGET_LIMIT = 2048, FIELD_LIMIT = 64, BODY_LIMIT = 16384;
  static final long BUDGET = 2_000_000_000L;
  static final class Error extends IOException {
    private static final long serialVersionUID = 1L;
    final int status;
    Error(int status) { this.status = status; }
  }
  static Error bad() { return new Error(400); }
  static boolean token(String s) {
    return s.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+");
  }
  static int length(String s) throws Error {
    if (!s.matches("[0-9]+")) throw bad();
    int n = 0;
    for (int i=0; i<s.length(); i++) {
      int d = s.charAt(i)-'0';
      if (n > (BODY_LIMIT-d)/10) throw new Error(413);
      n = n*10+d;
    }
    return n;
  }
  static HttpRequest read(FrameReader reader) throws IOException {
    byte[] raw = reader.header(HEADER_LIMIT, BUDGET);
    if (raw == null) return null;
    for (byte b : raw) if (b < 0) throw bad();
    String text = new String(raw, StandardCharsets.US_ASCII);


        String[] lines = text.substring(0,text.length()-4).split("\r\n",-1);
        String[] start = lines[0].split(" ",-1);
        if (start.length!=3 || !token(start[0]) || !start[2].equals("HTTP/1.1")) throw bad();
        if (start[1].length()>TARGET_LIMIT) throw new Error(414);
        if (!start[1].matches("/[A-Za-z0-9/_-]*")) throw bad();
        if (lines[0].length()>LINE_LIMIT || lines.length-1>FIELD_LIMIT) throw new Error(431);
        Map<String,String> fields = new HashMap<>();
        for (int i=1;i<lines.length;i++) {
          String line=lines[i];
          if (line.length()>LINE_LIMIT) throw new Error(431);
          int colon=line.indexOf(':');
          if (colon<1) throw bad();
          String name=line.substring(0,colon), value=line.substring(colon+1);
          if (!token(name) || !value.matches("[\\x20-\\x7e\\t]*")) throw bad();
          if (fields.putIfAbsent(name.toLowerCase(Locale.ROOT),value.strip())!=null) throw bad();
        }
        String host=fields.get("host");
        if (host==null || !host.matches("[A-Za-z0-9.-]+(:[0-9]{1,5})?")) throw bad();
        int colon=host.indexOf(':');
        if (colon>=0 && Integer.parseInt(host.substring(colon+1))>65535) throw bad();
        // Deliberately reject all transfer codings and protocol transitions.
        if (fields.containsKey("transfer-encoding") || fields.containsKey("upgrade")) throw bad();
        if (fields.containsKey("expect")) throw new Error(417);
        int size=length(fields.getOrDefault("content-length","0"));
        if (size>0 && !(start[0].equals("POST") && start[1].equals("/echo"))) throw bad();
        boolean keep=false, close=false;
        if (fields.containsKey("connection")) {
          for (String part:fields.get("connection").split(",",-1)) {
            String option=part.strip();
            if (!token(option)) throw bad();
            if (option.equalsIgnoreCase("keep-alive")) keep=true;
            else if (option.equalsIgnoreCase("close")) close=true;
            else throw bad();
          }
        }
        byte[] body=reader.body(size,BODY_LIMIT,BUDGET);
        return new HttpRequest(start[0],start[1],fields,body,keep&&!close);
    }
}
```

## Listing 3.4 LoomServer.java — snapshot for this chapter; superseded in Chapter 4 (PDF page 53)

```text
import java.io.*;
import java.net.*;
public final class LoomServer {
  static final int MAX_REQUESTS = 4;
  static HttpResponse dispatch(HttpRequest r) {
    if (r.method().equals("POST") && r.target().equals("/echo"))
         return new HttpResponse(200,"OK",r.body(),"application/octet-stream","");
    if (!r.method().equals("GET") && !r.method().equals("HEAD"))
         return new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","GET, HEAD");
    return switch (r.target()) {
       case "/hello" -> HttpResponse.text(200,"OK","Hello World");
       case "/health" -> HttpResponse.text(200,"OK","UP");
       case "/echo" -> new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","POST");
       default -> HttpResponse.text(404,"Not Found","Not found");
    };
  }
  static HttpResponse error(int code) {
    String reason=switch(code) {
       case 408 -> "Request Timeout";
       case 413 -> "Content Too Large";
       case 414 -> "URI Too Long";
       case 417 -> "Expectation Failed";
       case 431 -> "Request Header Fields Too Large";
       default -> "Bad Request";
    };
    // Empty error bodies also avoid sending content for malformed HEAD.
    return HttpResponse.text(code,reason,"");
  }
  static void handle(Socket socket) throws IOException {
    FrameReader reader=FrameReader.socket(socket);
    var out=socket.getOutputStream();
    for (int i=0;i<MAX_REQUESTS;i++) {
       HttpRequest request;
       try { request=HttpParser.read(reader); }
       catch (HttpParser.Error e) { error(e.status).write(out,false,false); return; }
       catch (FrameReader.TooLarge e) { error(431).write(out,false,false); return; }
       catch (EOFException e) { error(400).write(out,false,false); return; }
       catch (SocketTimeoutException e) { error(408).write(out,false,false); return; }
       if (request==null) return;
       boolean keep=request.keepAlive() && i+1<MAX_REQUESTS;
       dispatch(request).write(out,keep,request.method().equals("HEAD"));
       if (!keep) return;
    }


    }
    static void serve(ServerSocket listener) throws IOException {
      while (!listener.isClosed()) {
        try (Socket client=listener.accept()) {
          try { handle(client); } catch (IOException e) { /* isolate client failure */ }
        } catch (SocketException e) { if (!listener.isClosed()) throw e; }
      }
    }
    public static void main(String[] args) throws IOException {
      int port=args.length==0?8080:Integer.parseInt(args[0]);
      try (var listener=new ServerSocket()) {
        listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),port));
        System.out.println("LoomServer listening on "+listener.getLocalSocketAddress());
        serve(listener);
      }
    }
}
```

## Block 6 (PDF page 54)

```text
PASS nine strict syntax/framing rejection cases
PASS length overflow, target, line, field count and Expect limits
PASS fixed body followed by pipelined request
PASS four-request cap and close precedence
PASS invalid persistent request and truncated body
PASS HEAD semantics and recovery
PASS request defensive copies
```
