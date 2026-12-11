# Chapter 1 — Building the First Web Server

Every listing of this edition's chapter, in book order, with its caption and book page, followed by the commands and recorded output the chapter prints. Code is shown without the numbered tags of the printed book. Where a listing matches its file in this repository (ignoring layout), the file's lines are shown and the source location is given; the checker that produced this file reports any listing that differs. Transcripts here are the book's; this repository's own recordings are in `steps/transcripts/`.

## Listing 1.1 Step1Listen.java: open a door and wait for one visitor — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 4)

Source: `chapter01/steps/Step1Listen.java`.

```java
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
```

Commands and output (book page 5):

```text
java chapter01/steps/Step1Listen.java
```

Commands and output (book page 5):

```text
$ curl -sS http://127.0.0.1:8080/hello
curl: (52) Empty reply from server
```

Commands and output (book page 5):

```text
Listening on localhost/127.0.0.1:8080
Connected: /127.0.0.1:39046
Done.
```

## Listing 1.2 Step2Read.java (lines 12–17 of 22): read once and print — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 6)

Source: `chapter01/steps/Step2Read.java`, lines 12–17.

```java
try (Socket client = listener.accept()) {
  byte[] buffer = new byte[4096];
  int n = client.getInputStream().read(buffer);
  System.out.println("Read " + n + " bytes:");
  String text = new String(buffer, 0, Math.max(n, 0), StandardCharsets.US_ASCII);
  System.out.print(text);
```

Imports added in this step: java.nio.charset.StandardCharsets.

Commands and output (book page 6):

```text
java chapter01/steps/Step2Read.java
```

Commands and output (book page 7):

```text
Listening on localhost/127.0.0.1:8080
Read 82 bytes:
GET /hello HTTP/1.1
Host: 127.0.0.1:8080
User-Agent: curl/8.5.0
Accept: */*

Done.
```

## Listing 1.3 Step3Hello.java (lines 13–25 of 30): answer one request — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 8)

Source: `chapter01/steps/Step3Hello.java`, lines 13–25.

```java
try (Socket client = listener.accept()) {
  client.getInputStream().read(new byte[4096]);

  byte[] body = "Hello World\n".getBytes(StandardCharsets.UTF_8);
  String head = "HTTP/1.1 200 OK\r\n"
      + "Content-Type: text/plain; charset=utf-8\r\n"
      + "Content-Length: " + body.length + "\r\n"
      + "Connection: close\r\n"
      + "\r\n";
  OutputStream out = client.getOutputStream();
  out.write(head.getBytes(StandardCharsets.US_ASCII));
  out.write(body);
  out.flush();
```

Imports added in this step: java.io.OutputStream.

Commands and output (book page 9):

```text
java chapter01/steps/Step3Hello.java
```

Commands and output (book page 9):

```text
$ curl -i -sS http://127.0.0.1:8080/hello
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World

$ curl -sS http://127.0.0.1:8080/hello
curl: (7) Failed to connect to 127.0.0.1 port 8080 after 0 ms: Couldn't connect to server
```

Commands and output (book page 9):

```text
$ curl -sS http://127.0.0.1:8080/hello
Héllo Wörl
```

## Listing 1.4 Step4Loop.java (lines 14–30 of 43): accept, handle, repeat — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 10)

Source: `chapter01/steps/Step4Loop.java`, lines 14–30.

```java
    while (true) {
      try (Socket client = listener.accept()) {
        handle(client);
      } catch (IOException e) {
        System.out.println("Client failed: " + e);
      }
    }
  }
}

static void handle(Socket client) throws IOException {
  byte[] buffer = new byte[4096];
  int n = client.getInputStream().read(buffer);
  if (n < 0) return;
  String text = new String(buffer, 0, n, StandardCharsets.US_ASCII);
  String requestLine = text.lines().findFirst().orElse("");
  System.out.println(client.getRemoteSocketAddress() + "  " + requestLine);
```

Imports added in this step: java.io.IOException.

Commands and output (book page 11):

```text
java chapter01/steps/Step4Loop.java
```

Commands and output (book page 11):

```text
$ curl -sS http://127.0.0.1:8080/hello
Hello World
$ curl -sS http://127.0.0.1:8080/goodbye
Hello World
$ curl -sS http://127.0.0.1:8080/
Hello World
```

Commands and output (book page 11):

```text
Listening on localhost/127.0.0.1:8080
/127.0.0.1:PORT  GET /hello HTTP/1.1
/127.0.0.1:PORT  GET /goodbye HTTP/1.1
/127.0.0.1:PORT  GET / HTTP/1.1
```

## Listing 1.5 Step5Route.java (lines 32–40 of 57): choose a reply — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 12)

Source: `chapter01/steps/Step5Route.java`, lines 32–40.

```java
String[] parts = requestLine.split(" ");
if (parts.length != 3) {
  respond(client, 400, "Bad Request", "Bad request\n");
  return;
}
switch (parts[1]) {
  case "/hello" -> respond(client, 200, "OK", "Hello World\n");
  case "/health" -> respond(client, 200, "OK", "UP\n");
  default -> respond(client, 404, "Not Found", "Not found\n");
```

## Listing 1.6 Step5Route.java (lines 44–56 of 57): one method writes every reply — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 12)

Source: `chapter01/steps/Step5Route.java`, lines 44–56.

```java
static void respond(Socket client, int status, String reason, String text)
    throws IOException {
  byte[] body = text.getBytes(StandardCharsets.UTF_8);
  String head = "HTTP/1.1 " + status + " " + reason + "\r\n"
      + "Content-Type: text/plain; charset=utf-8\r\n"
      + "Content-Length: " + body.length + "\r\n"
      + "Connection: close\r\n"
      + "\r\n";
  OutputStream out = client.getOutputStream();
  out.write(head.getBytes(StandardCharsets.US_ASCII));
  out.write(body);
  out.flush();
}
```

Commands and output (book page 12):

```text
java chapter01/steps/Step5Route.java
```

Commands and output (book page 13):

```text
$ curl -i -sS http://127.0.0.1:8080/hello
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World

$ curl -sS http://127.0.0.1:8080/health
UP
$ curl -sS http://127.0.0.1:8080/goodbye
Not found
```

Commands and output (book page 13):

```text
nc 127.0.0.1 8080
```

Commands and output (book page 13):

```text
$ curl -sS -v --max-time 5 http://127.0.0.1:8080/health
* Connected to 127.0.0.1 (127.0.0.1) port 8080
* Operation timed out after 5002 milliseconds with 0 bytes received
curl: (28) Operation timed out after 5002 milliseconds with 0 bytes received
```

Commands and output (book page 14):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health # the silent client is closed one second later
UP
answered after 0.997309 s
```

## Listing 1.7 LoomServer.java (lines 14–15 of 74): the two limits of version 0.1 — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 15)

Source: `chapter01/steps/LoomServer.java`, lines 14–15.

```java
static final int MAX_REQUEST_BYTES = 4096;
static final int READ_TIMEOUT_MILLIS = 2000;
```

## Listing 1.8 LoomServer.java (lines 33–44 of 74): version 0.1: wait two seconds and no longer — step program written for this edition; compiled and recorded by scripts/record-chapter01.sh (book page 16)

Source: `chapter01/steps/LoomServer.java`, lines 33–44.

```java
static void handle(Socket client) throws IOException {
  client.setSoTimeout(READ_TIMEOUT_MILLIS);
  byte[] buffer = new byte[MAX_REQUEST_BYTES];
  int n;
  try {
    n = client.getInputStream().read(buffer);
  } catch (SocketTimeoutException e) {
    System.out.println(client.getRemoteSocketAddress() + "  (silent for 2 s)");
    respond(client, 408, "Request Timeout", "Request timeout\n");
    return;
  }
  if (n < 0) return;
```

Commands and output (book page 16):

```text
java chapter01/steps/LoomServer.java
nc 127.0.0.1 8080          # second terminal: connect, type nothing
```

Commands and output (book page 16):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health
UP
answered after 1.908650 s
```

Commands and output (book page 17):

```text
# what the silent client received:
HTTP/1.1 408 Request Timeout
Content-Type: text/plain; charset=utf-8
Content-Length: 16
Connection: close

Request timeout
```

Commands and output (book page 17):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health # three silent clients are already connected
UP
answered after 5.901188 s
```

Commands and output (book page 18):

```text
$ (printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1 8080
HTTP/1.1 400 Bad Request
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Bad request
```

Commands and output (book page 19):

```text
$ printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 8080
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World
```

Commands and output (book page 19):

```text
LoomServer v0.1 listening on localhost/127.0.0.1:8080
/127.0.0.1:PORT  (silent for 2 s)
/127.0.0.1:PORT  GET /health HTTP/1.1
/127.0.0.1:PORT  (silent for 2 s)
/127.0.0.1:PORT  (silent for 2 s)
/127.0.0.1:PORT  (silent for 2 s)
/127.0.0.1:PORT  GET /health HTTP/1.1
/127.0.0.1:PORT  GET /hel
/127.0.0.1:PORT  DELETE /hello WHATEVER
```
