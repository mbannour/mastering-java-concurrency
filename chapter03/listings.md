# Chapter 3 — HTTP Parsing and Protocol Limits

Every listing of this edition's chapter, in book order, with its caption and book page, followed by the commands and recorded output the chapter prints. Code is shown without the numbered tags of the printed book. Where a listing matches its file in this repository (ignoring layout), the file's lines are shown and the source location is given; the checker that produced this file reports any listing that differs. Transcripts here are the book's; this repository's own recordings are in `steps/transcripts/`.

Commands and output (book page 55):

```text
$ printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 8080
HTTP/1.1 200 OK
```

Commands and output (book page 56):

```text
javac -d out chapter03/steps/*.java
```

## Listing 3.1 Step1Method.java (lines 54–66 of 84): all three words of the request line — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 56)

Source: `chapter03/steps/Step1Method.java`, lines 54–66.

```java
String[] parts = requestLine.split(" ", -1);
if (parts.length != 3 || !parts[2].equals("HTTP/1.1")) {
  respond(client, 400, "Bad Request", "", "Bad request\n");
  return;
}
if (!parts[0].equals("GET")) {
  respond(client, 405, "Method Not Allowed", "Allow: GET\r\n", "GET only\n");
  return;
}
switch (parts[1]) {
  case "/hello" -> respond(client, 200, "OK", "", "Hello World\n");
  case "/health" -> respond(client, 200, "OK", "", "UP\n");
  default -> respond(client, 404, "Not Found", "", "Not found\n");
```

## Listing 3.2 Step1Method.java (lines 70–83 of 84): a reply with optional extra fields — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 57)

Source: `chapter03/steps/Step1Method.java`, lines 70–83.

```java
static void respond(Socket client, int status, String reason,
    String extraFields, String text) throws IOException {
  byte[] body = text.getBytes(StandardCharsets.UTF_8);
  String head = "HTTP/1.1 " + status + " " + reason + "\r\n"
      + "Content-Type: text/plain; charset=utf-8\r\n"
      + "Content-Length: " + body.length + "\r\n"
      + extraFields
      + "Connection: close\r\n"
      + "\r\n";
  OutputStream out = client.getOutputStream();
  out.write(head.getBytes(StandardCharsets.US_ASCII));
  out.write(body);
  out.flush();
}
```

Commands and output (book page 57):

```text
java -cp out Step1Method
```

Commands and output (book page 57):

```text
$ printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ printf 'DELETE /hello HTTP/1.1\r\nHost: localhost\r\n\r\n' | nc 127.0.0.1 8080
HTTP/1.1 405 Method Not Allowed
Content-Type: text/plain; charset=utf-8
Content-Length: 9
Allow: GET
Connection: close

$ curl -sS http://127.0.0.1:8080/hello
Hello World
```

Commands and output (book page 58):

```text
$ printf 'GET /hello HTTP/1.1\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 200 OK
$ printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\nContent-Length: 50\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 200 OK
```

## Listing 3.3 Step2Fields.java (lines 87–101 of 117): header fields into a map, or nothing — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 59)

Source: `chapter03/steps/Step2Fields.java`, lines 87–101.

```java
/** Header fields by lower-case name, or null if any line is not one valid field. */
static Map<String, String> fields(String[] lines) {
  Map<String, String> fields = new HashMap<>();
  for (int i = 1; i < lines.length; i++) {
    int colon = lines[i].indexOf(':');
    if (colon < 1) return null;
    String name = lines[i].substring(0, colon);
    String value = lines[i].substring(colon + 1);
    if (!name.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+")) return null;
    if (!value.matches("[\\x20-\\x7e\\t]*")) return null;
    String key = name.toLowerCase(Locale.ROOT);
    if (fields.putIfAbsent(key, value.strip()) != null) return null;
  }
  return fields;
}
```

Imports added in this step: java.util.HashMap, java.util.Locale, java.util.Map.

## Listing 3.4 Step2Fields.java (lines 54–62 of 117): before decoding, and after — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 60)

Source: `chapter03/steps/Step2Fields.java`, lines 54–62.

```java
for (byte b : header) {
  if (b < 0) {
    respond(client, 400, "Bad Request", "", "Bad request\n");
    return;
  }
}
String text = new String(header, StandardCharsets.US_ASCII);
String[] lines = text.substring(0, text.length() - 4).split("\r\n", -1);
String requestLine = lines[0];
```

## Listing 3.5 Step2Fields.java (lines 70–75 of 117): Host is required — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 60)

Source: `chapter03/steps/Step2Fields.java`, lines 70–75.

```java
Map<String, String> fields = fields(lines);
String host = fields == null ? null : fields.get("host");
if (host == null || !host.matches("[A-Za-z0-9.-]+(:[0-9]{1,5})?")) {
  respond(client, 400, "Bad Request", "", "Bad request\n");
  return;
}
```

Commands and output (book page 60):

```text
java -cp out Step2Fields
```

Commands and output (book page 61):

```text
$ printf 'GET /hello HTTP/1.1\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\nContent-Length: 50\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ printf 'GET /hello HTTP/1.1\r\nHost : localhost\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ curl -sS http://127.0.0.1:8080/hello
Hello World
```

Commands and output (book page 61):

```text
java -cp out CopyLab
```

Commands and output (book page 62):

```text
$ java -cp out CopyLab
careless record, after the caller changed its own array: jello
careless record, after a reader changed what it was given: cello
HttpRequest, after the same two changes: hello
HttpRequest, after the caller changed its map: localhost
HttpRequest.headers().put: UnsupportedOperationException
```

## Listing 3.6 HttpRequest.java: a request that cannot be changed after it is built — snapshot for this chapter; superseded in Chapter 9 (source/HttpRequest.java adds the connection deadline) (book page 62)

Source: `chapter03/steps/HttpRequest.java`.

```java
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

## Listing 3.7 HttpResponse.java: a response, and the only code that writes one — compiled on JDK 21; identical to source/HttpResponse.java; exercised by ServerTest and LifecycleTest (book page 63)

Source: `chapter03/steps/HttpResponse.java`.

```java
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

## Listing 3.8 Step3Messages.java (lines 48–72 of 120): read, parse, dispatch, write — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 64)

Source: `chapter03/steps/Step3Messages.java`, lines 48–72.

```java
static void handle(Socket client) throws IOException {
  FrameReader reader = FrameReader.socket(client);
  OutputStream out = client.getOutputStream();
  HttpRequest request;
  try {
    byte[] header = reader.header(MAX_HEADER_BYTES, HEADER_BUDGET_NANOS);
    if (header == null) return;
    request = parse(header);
  } catch (Refused e) {
    error(e.status).write(out, false, false);
    return;
  } catch (FrameReader.TooLarge e) {
    error(431).write(out, false, false);
    return;
  } catch (EOFException e) {
    error(400).write(out, false, false);
    return;
  } catch (SocketTimeoutException e) {
    error(408).write(out, false, false);
    return;
  }
  System.out.println(client.getRemoteSocketAddress() + "  "
      + request.method() + " " + request.target());
  dispatch(request).write(out, false, false);
}
```

## Listing 3.9 Step3Messages.java (lines 23–31 of 120): the parser's way of saying no — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 65)

Source: `chapter03/steps/Step3Messages.java`, lines 23–31.

```java
/** The parser's way of saying no: the status to answer with. */
static final class Refused extends IOException {
  private static final long serialVersionUID = 1L;
  final int status;

  Refused(int status) {
    this.status = status;
  }
}
```

## Listing 3.10 Step3Messages.java (lines 99–110 of 120): a request in, a response out — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 65)

Source: `chapter03/steps/Step3Messages.java`, lines 99–110.

```java
/** A request value in, a response value out. Never touches the socket either. */
static HttpResponse dispatch(HttpRequest request) {
  if (!request.method().equals("GET")) {
    return new HttpResponse(405, "Method Not Allowed", new byte[0],
        "text/plain", "GET");
  }
  return switch (request.target()) {
    case "/hello" -> HttpResponse.text(200, "OK", "Hello World");
    case "/health" -> HttpResponse.text(200, "OK", "UP");
    default -> HttpResponse.text(404, "Not Found", "Not found");
  };
}
```

Commands and output (book page 65):

```text
java -cp out Step3Messages
```

Commands and output (book page 66):

```text
$ printf 'GET /hello HTTP/1.1\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ curl -sS -w '\n' http://127.0.0.1:8080/hello
Hello World
$ curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/$(printf 'a%.0s' $(seq 3000))
404
```

Commands and output (book page 66):

```text
java -cp out LengthLab
```

Commands and output (book page 67):

```text
$ java -cp out LengthLab
Content-Length: 5
   Integer.parseInt        -> 5
   digits, checked after   -> 5   accepted
   digits, checked before  -> 5   accepted
Content-Length: 16384
   Integer.parseInt        -> 16384
   digits, checked after   -> 16384   accepted
   digits, checked before  -> 16384   accepted
Content-Length: 16385
   Integer.parseInt        -> 16385
   digits, checked after   -> 16385   refused
   digits, checked before  -> refused
Content-Length: 4294967301
   Integer.parseInt        -> NumberFormatException
   digits, checked after   -> 5   accepted
   digits, checked before  -> refused
Content-Length: 99999999999999999999
   Integer.parseInt        -> NumberFormatException
   digits, checked after   -> 1661992959   refused
   digits, checked before  -> refused
```

## Listing 3.11 HttpParser.java (lines 4–26 of 70): limits, and a length that cannot overflow — snapshot for this chapter; superseded in Chapter 7 (source/HttpParser.java adds read(FrameReader, Deadline)) (book page 68)

Source: `chapter03/steps/HttpParser.java`, lines 4–26.

```java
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
```

Imports in this file: java.io.*, java.nio.charset.StandardCharsets, java.util.*.

## Listing 3.12 HttpParser.java (lines 27–47 of 70): the request line and the fields — snapshot for this chapter; superseded in Chapter 7 (book page 69)

Source: `chapter03/steps/HttpParser.java`, lines 27–47.

```java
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
```

## Listing 3.13 HttpParser.java (lines 48–70 of 70): host, body framing and connection options — snapshot for this chapter; superseded in Chapter 7 (book page 70)

Source: `chapter03/steps/HttpParser.java`, lines 48–70.

```java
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

## Listing 3.14 Step4Strict.java (lines 29–52 of 84): the server hands the reader to the parser — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 71)

Source: `chapter03/steps/Step4Strict.java`, lines 29–52.

```java
static void handle(Socket client) throws IOException {
  FrameReader reader = FrameReader.socket(client);
  OutputStream out = client.getOutputStream();
  HttpRequest request;
  try {
    request = HttpParser.read(reader);
  } catch (HttpParser.Error e) {
    error(e.status).write(out, false, false);
    return;
  } catch (FrameReader.TooLarge e) {
    error(431).write(out, false, false);
    return;
  } catch (EOFException e) {
    error(400).write(out, false, false);
    return;
  } catch (SocketTimeoutException e) {
    error(408).write(out, false, false);
    return;
  }
  if (request == null) return;
  System.out.println(client.getRemoteSocketAddress() + "  "
      + request.method() + " " + request.target());
  dispatch(request).write(out, false, request.method().equals("HEAD"));
}
```

## Listing 3.15 Step4Strict.java (lines 54–71 of 84): a route with a body — step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 72)

Source: `chapter03/steps/Step4Strict.java`, lines 54–71.

```java
static HttpResponse dispatch(HttpRequest request) {
  String method = request.method();
  if (method.equals("POST") && request.target().equals("/echo")) {
    return new HttpResponse(200, "OK", request.body(),
        "application/octet-stream", "");
  }
  if (!method.equals("GET") && !method.equals("HEAD")) {
    return new HttpResponse(405, "Method Not Allowed", new byte[0],
        "text/plain", "GET, HEAD");
  }
  return switch (request.target()) {
    case "/hello" -> HttpResponse.text(200, "OK", "Hello World");
    case "/health" -> HttpResponse.text(200, "OK", "UP");
    case "/echo" -> new HttpResponse(405, "Method Not Allowed", new byte[0],
        "text/plain", "POST");
    default -> HttpResponse.text(404, "Not Found", "Not found");
  };
}
```

Commands and output (book page 72):

```text
java -cp out Step4Strict
```

Commands and output (book page 72):

```text
$ curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/$(printf 'a%.0s' $(seq 3000))
414
$ (printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\n'; for i in $(seq 70); do printf 'X-%s: 1\r\n' $i; done; printf '\r\n') | nc 127.0.0.1 8080 | head -1
HTTP/1.1 431 Request Header Fields Too Large
```

Commands and output (book page 73):

```text
$ curl -sS -w '\n' -d hello http://127.0.0.1:8080/echo
hello
$ printf 'POST /echo HTTP/1.1\r\nHost: localhost\r\nContent-Length: 4294967301\r\n\r\nhello' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 413 Content Too Large
$ printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\n\r\nhello' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
$ curl -sS -o /dev/null -w '%{http_code}\n' -H 'Transfer-Encoding: chunked' -d hello http://127.0.0.1:8080/echo
400
$ curl -sS -o /dev/null -w '%{http_code}\n' -H 'Expect: 100-continue' -d hello http://127.0.0.1:8080/echo
417
$ curl -sS -I http://127.0.0.1:8080/hello
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 11
Connection: close
```

## Listing 3.16 Step5FreshReader.java (lines 31–60 of 92): several requests on one connection, first attempt — deliberately broken; step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 74)

Source: `chapter03/steps/Step5FreshReader.java`, lines 31–60.

```java
static void handle(Socket client) throws IOException {
  OutputStream out = client.getOutputStream();
  for (int i = 0; i < MAX_REQUESTS; i++) {
    FrameReader reader = FrameReader.socket(client);   // a new reader each time
    HttpRequest request;
    try {
      request = HttpParser.read(reader);
    } catch (HttpParser.Error e) {
      error(e.status).write(out, false, false);
      return;
    } catch (FrameReader.TooLarge e) {
      error(431).write(out, false, false);
      return;
    } catch (EOFException e) {
      error(400).write(out, false, false);
      return;
    } catch (SocketTimeoutException e) {
      System.out.println(client.getRemoteSocketAddress()
          + "  (no request within 2 s)");
      error(408).write(out, false, false);
      return;
    }
    if (request == null) return;
    System.out.println(client.getRemoteSocketAddress() + "  "
        + request.method() + " " + request.target());
    boolean keep = request.keepAlive() && i + 1 < MAX_REQUESTS;
    dispatch(request).write(out, keep, request.method().equals("HEAD"));
    if (!keep) return;
  }
}
```

Commands and output (book page 75):

```text
java -cp out PipelineLab
```

Commands and output (book page 75):

```text
$ java -cp out PipelineLab
Both requests delivered by one read.
   new reader per request: /hello, then nothing (end of stream)
   one reader for both:    /hello, then /health
The same stream cut into pieces of 1 to 124 bytes.
   new reader per request: both requests seen in 16 of 124 cases
   one reader for both:    both requests seen in 124 of 124 cases
```

Commands and output (book page 75):

```text
java -cp out Step5FreshReader
```

Commands and output (book page 75):

```text
$ printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nConnection: keep-alive\r\n\r\nGET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' | nc 127.0.0.1 8080 | grep -E '^(HTTP|Hello|UP)'
HTTP/1.1 200 OK
Hello World
HTTP/1.1 408 Request Timeout
```

## Listing 3.17 LoomServer.java (lines 29–44 of 60): version 0.3: one reader for the life of the connection — snapshot for this chapter; superseded in Chapter 4; step program written for this edition; compiled and recorded by scripts/record-chapter03.sh (book page 76)

Source: `chapter03/steps/LoomServer.java`, lines 29–44.

```java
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
```

Commands and output (book page 76):

```text
java -cp out LoomServer
```

Commands and output (book page 76):

```text
$ printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nConnection: keep-alive\r\n\r\nGET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' | nc 127.0.0.1 8080 | grep -E '^(HTTP|Hello|UP)'
HTTP/1.1 200 OK
Hello World
HTTP/1.1 200 OK
UP
```

Commands and output (book page 77):

```text
$ curl -sS -H 'Connection: keep-alive' -o /dev/null -w '%{http_code} new connections: %{num_connects}\n' http://127.0.0.1:8080/hello http://127.0.0.1:8080/health http://127.0.0.1:8080/hello http://127.0.0.1:8080/health http://127.0.0.1:8080/hello
200 new connections: 1
200 new connections: 0
200 new connections: 0
200 new connections: 0
200 new connections: 1
```

Commands and output (book page 77):

```text
$ curl -sS -w '\n' -d 'hello again' http://127.0.0.1:8080/echo
hello again
$ printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 8080 | head -1
HTTP/1.1 400 Bad Request
```
