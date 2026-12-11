# Chapter 2 — TCP Streams and Message Framing

Every listing of this edition's chapter, in book order, with its caption and book page, followed by the commands and recorded output the chapter prints. Code is shown without the numbered tags of the printed book. Where a listing matches its file in this repository (ignoring layout), the file's lines are shown and the source location is given; the checker that produced this file reports any listing that differs. Transcripts here are the book's; this repository's own recordings are in `steps/transcripts/`.

Commands and output (book page 27):

```text
$ (printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1 8080
HTTP/1.1 400 Bad Request
```

## Listing 2.1 Step1UntilBlankLine.java (lines 65–87 of 102): read until the blank line — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 29)

Source: `chapter02/steps/Step1UntilBlankLine.java`, lines 65–87.

```java
static byte[] readHeader(Socket client) throws IOException {
  InputStream in = client.getInputStream();
  var collected = new ByteArrayOutputStream();
  List<Integer> sizes = new ArrayList<>();
  byte[] chunk = new byte[4096];
  while (true) {
    int n = in.read(chunk);
    if (n < 0) return null;
    sizes.add(n);
    collected.write(chunk, 0, n);
    String soFar = collected.toString(StandardCharsets.US_ASCII);
    if (soFar.contains("\r\n\r\n")) {
      System.out.println("  header complete after "
          + describe(sizes, collected.size()));
      return collected.toByteArray();
    }
  }
}

static String describe(List<Integer> sizes, int total) {
  String reads = sizes.size() + " read(s), " + total + " bytes";
  return sizes.size() <= 6 ? reads + " " + sizes : reads;
}
```

Imports added in this step: java.io.ByteArrayOutputStream, java.io.InputStream, java.util.ArrayList, java.util.List.

## Listing 2.2 Step1UntilBlankLine.java (lines 39–48 of 102): handle calls the new method — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 30)

Source: `chapter02/steps/Step1UntilBlankLine.java`, lines 39–48.

```java
byte[] header;
try {
  header = readHeader(client);
} catch (SocketTimeoutException e) {
  System.out.println(client.getRemoteSocketAddress() + "  (silent for 2 s)");
  respond(client, 408, "Request Timeout", "Request timeout\n");
  return;
}
if (header == null) return;
String text = new String(header, StandardCharsets.US_ASCII);
```

Commands and output (book page 30):

```text
java chapter02/steps/Step1UntilBlankLine.java
```

Commands and output (book page 30):

```text
$ (printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1 8080
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World
```

Commands and output (book page 30):

```text
Step 1 listening on localhost/127.0.0.1:8080
   header complete after 2 read(s), 40 bytes [8, 32]
/127.0.0.1:PORT  GET /hello HTTP/1.1
```

Commands and output (book page 32):

```text
$ java chapter02/steps/SlowClient.java 200
connected, sending...
sent 41 of 41 bytes, one every 200 ms
reply after 8.2 s: HTTP/1.1 200 OK
```

Commands and output (book page 32):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health # started as soon as the slow client had connected
UP
answered after 7.970727 s
```

Commands and output (book page 33):

```text
  header complete after 41 read(s), 41 bytes
/127.0.0.1:PORT  GET /health HTTP/1.1
  header complete after 1 read(s), 83 bytes [83]
/127.0.0.1:PORT  GET /health HTTP/1.1
```

## Listing 2.3 Step2Budget.java (lines 65–87 of 107): one budget, however many reads — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 34)

Source: `chapter02/steps/Step2Budget.java`, lines 65–87.

```java
static byte[] readHeader(Socket client) throws IOException {
  InputStream in = client.getInputStream();
  var collected = new ByteArrayOutputStream();
  List<Integer> sizes = new ArrayList<>();
  byte[] chunk = new byte[4096];
  long start = System.nanoTime();
  try {
    while (true) {
      long left = HEADER_BUDGET_NANOS - (System.nanoTime() - start);
      if (left <= 0) throw new SocketTimeoutException("header budget used up");
      client.setSoTimeout((int) (1 + (left - 1) / 1_000_000));
      int n = in.read(chunk);
      if (n < 0) return null;
      sizes.add(n);
      collected.write(chunk, 0, n);
      String soFar = collected.toString(StandardCharsets.US_ASCII);
      if (soFar.contains("\r\n\r\n")) return collected.toByteArray();
    }
  } finally {
    System.out.println("  stopped reading after "
        + describe(sizes, collected.size()));
  }
}
```

Commands and output (book page 35):

```text
java chapter02/steps/Step2Budget.java
```

Commands and output (book page 35):

```text
$ java chapter02/steps/SlowClient.java 200
connected, sending...
sent 11 of 41 bytes, one every 200 ms
reply after 2.2 s: HTTP/1.1 408 Request Timeout
```

Commands and output (book page 35):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health # started as soon as the slow client had connected
UP
answered after 2.001988 s
```

Commands and output (book page 36):

```text
$ head -c 3000000 /dev/zero | tr '\0' 'a' | nc 127.0.0.1 8080
HTTP/1.1 408 Request Timeout
Content-Type: text/plain; charset=utf-8
Content-Length: 16
Connection: close

Request timeout
```

Commands and output (book page 36):

```text
stopped reading after 746 read(s), 3000000 bytes
```

## Listing 2.4 Step3Limit.java (lines 73–97 of 112): a limit, and one look at each byte — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 37)

Source: `chapter02/steps/Step3Limit.java`, lines 73–97.

```java
static byte[] readHeader(Socket client) throws IOException {
  InputStream in = client.getInputStream();
  byte[] header = new byte[MAX_HEADER_BYTES];
  byte[] chunk = new byte[4096];
  int size = 0;
  int tail = 0;
  long start = System.nanoTime();
  while (true) {
    long left = HEADER_BUDGET_NANOS - (System.nanoTime() - start);
    if (left <= 0) throw new SocketTimeoutException("header budget used up");
    client.setSoTimeout((int) (1 + (left - 1) / 1_000_000));
    int n = in.read(chunk);
    if (n < 0) return null;
    for (int i = 0; i < n; i++) {
      if (size == MAX_HEADER_BYTES) throw new HeaderTooLarge();
      header[size++] = chunk[i];
      tail = (tail << 8) | (chunk[i] & 255);
      if (tail == 0x0d0a0d0a) {
        // Bytes i+1 .. n-1 of this chunk came after the blank line.
        // They are dropped.
        return Arrays.copyOf(header, size);
      }
    }
  }
}
```

Imports added in this step: java.util.Arrays.

## Listing 2.5 Step3Limit.java (lines 18–22 of 112): the limit and its exception — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 38)

Source: `chapter02/steps/Step3Limit.java`, lines 18–22.

```java
static final int MAX_HEADER_BYTES = 8192;

static final class HeaderTooLarge extends IOException {
  private static final long serialVersionUID = 1L;
}
```

## Listing 2.6 Step3Limit.java (lines 49–54 of 112): a reply for the oversized header — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 38)

Source: `chapter02/steps/Step3Limit.java`, lines 49–54.

```java
} catch (HeaderTooLarge e) {
  System.out.println(client.getRemoteSocketAddress()
      + "  (header over " + MAX_HEADER_BYTES + " bytes)");
  respond(client, 431, "Request Header Fields Too Large", "Header too large\n");
  return;
}
```

Commands and output (book page 38):

```text
java chapter02/steps/Step3Limit.java
```

Commands and output (book page 38):

```text
$ for i in 1 2 3 4 5; do head -c 3000000 /dev/zero | tr '\0' 'a' | nc 127.0.0.1 8080 | head -1; echo "run $i done"; done
HTTP/1.1 431 Request Header Fields Too Large
run 1 done
HTTP/1.1 431 Request Header Fields Too Large
run 2 done
HTTP/1.1 431 Request Header Fields Too Large
run 3 done
run 4 done
run 5 done

5 refusals logged by the server
```

## Listing 2.7 Step4Leftover.java (lines 33–41 of 48): two requests, two calls — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 40)

Source: `chapter02/steps/Step4Leftover.java`, lines 33–41.

```java
public static void main(String[] args) throws IOException {
  String first = "GET /first HTTP/1.1\r\nHost: localhost\r\n\r\n";
  String second = "GET /second HTTP/1.1\r\nHost: localhost\r\n\r\n";
  byte[] bytes = (first + second).getBytes(StandardCharsets.US_ASCII);
  InputStream in = new ByteArrayInputStream(bytes);
  System.out.println("The stream holds 2 requests, " + bytes.length + " bytes.");
  System.out.println("first call : " + describe(readHeader(in)));
  System.out.println("second call: " + describe(readHeader(in)));
}
```

Imports in this file: java.io.ByteArrayInputStream, java.io.IOException, java.io.InputStream, java.nio.charset.StandardCharsets, java.util.Arrays.

Commands and output (book page 40):

```text
java chapter02/steps/Step4Leftover.java
```

Commands and output (book page 40):

```text
$ java chapter02/steps/Step4Leftover.java
The stream holds 2 requests, 81 bytes.
first call : GET /first HTTP/1.1  (40 bytes)
second call: nothing. End of stream.
```

## Listing 2.8 Step5Reader.java (lines 17–49 of 97): a reader that keeps its buffer — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 42)

Source: `chapter02/steps/Step5Reader.java`, lines 17–49.

```java
static final class Reader {
  private final Source source;
  private final byte[] buffer = new byte[4096];
  private int pos;
  private int end;

  Reader(Source source) {
    this.source = source;
  }

  private int next() throws IOException {
    if (pos == end) {
      int n = source.read(buffer);
      if (n < 0) return -1;
      pos = 0;
      end = n;
    }
    return buffer[pos++] & 255;
  }

  byte[] header(int limit) throws IOException {
    byte[] header = new byte[limit];
    int tail = 0;
    for (int size = 0; size < limit; size++) {
      int b = next();
      if (b < 0) return null;
      header[size] = (byte) b;
      tail = (tail << 8) | b;
      if (tail == 0x0d0a0d0a) return Arrays.copyOf(header, size + 1);
    }
    throw new IOException("header too large");
  }
}
```

Imports in this file: java.io.IOException, java.nio.charset.StandardCharsets, java.util.Arrays.

## Listing 2.9 Step5Reader.java (lines 12–14 of 97): where bytes come from — step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 43)

Source: `chapter02/steps/Step5Reader.java`, lines 12–14.

```java
interface Source {
  int read(byte[] target) throws IOException;
}
```

Commands and output (book page 43):

```text
java chapter02/steps/Step5Reader.java
```

Commands and output (book page 44):

```text
$ java chapter02/steps/Step5Reader.java
Everything in one read:
  first call : GET /first HTTP/1.1  (40 bytes)
  second call: GET /second HTTP/1.1  (41 bytes)
  third call : nothing. End of stream.
Cut into pieces of 1, 2, 3 ... 81 bytes:
  81 of 81 ways gave the same two requests.
```

## Listing 2.10 FrameReader.java (lines 4–16 of 68): state, and a source that is told how long it may wait — compiled on JDK 21; byte for byte the class in source/; exercised by FrameLab, ServerTest and every server generation (book page 45)

Source: `chapter02/steps/FrameReader.java`, lines 4–16.

```java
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
```

Imports in this file: java.io.*, java.net.*, java.util.Arrays.

## Listing 2.11 FrameReader.java (lines 17–24 of 68): a source over a socket — compiled on JDK 21; byte for byte the class in source/; exercised by FrameLab, ServerTest and every server generation (book page 45)

Source: `chapter02/steps/FrameReader.java`, lines 17–24.

```java
static FrameReader socket(Socket socket) throws IOException {
  InputStream in = socket.getInputStream();
  return new FrameReader((b, left) -> {
    long ms = 1 + (left - 1) / 1_000_000;
    socket.setSoTimeout((int)Math.min(Integer.MAX_VALUE, ms));
    return in.read(b);
  }, 4096);
}
```

## Listing 2.12 FrameReader.java (lines 25–36 of 68): one byte, under the budget — compiled on JDK 21; byte for byte the class in source/; exercised by FrameLab, ServerTest and every server generation (book page 46)

Source: `chapter02/steps/FrameReader.java`, lines 25–36.

```java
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
```

## Listing 2.13 FrameReader.java (lines 37–54 of 68): a header, or one of three reasons why not — compiled on JDK 21; byte for byte the class in source/; exercised by FrameLab, ServerTest and every server generation (book page 47)

Source: `chapter02/steps/FrameReader.java`, lines 37–54.

```java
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
```

## Listing 2.14 FrameReader.java (lines 55–68 of 68): a body of exactly the declared length — compiled on JDK 21; byte for byte the class in source/; exercised by FrameLab, ServerTest and every server generation (book page 48)

Source: `chapter02/steps/FrameReader.java`, lines 55–68.

```java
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

Commands and output (book page 48):

```text
$ javac -d out chapter02/steps/*.java
$ java -cp out FrameLab
header, 3-byte body, header, clean end: 103 of 103 fragmentations gave the same frames
header of 27 bytes, limit 27: accepted
header of 27 bytes, limit 26: TooLarge
end of stream before any byte: null (a clean end)
end of stream inside a header: EOFException (Incomplete header)
a read that outlasts a 20 ms budget: SocketTimeoutException
```

## Listing 2.15 LoomServer.java (lines 35–50 of 80): version 0.2: the server asks for a header and gets one — snapshot for this chapter; superseded in Chapter 3; step program written for this edition; compiled and recorded by scripts/record-chapter02.sh (book page 49)

Source: `chapter02/steps/LoomServer.java`, lines 35–50.

```java
static void handle(Socket client) throws IOException {
  FrameReader reader = FrameReader.socket(client);
  byte[] header;
  try {
    header = reader.header(MAX_HEADER_BYTES, HEADER_BUDGET_NANOS);
  } catch (SocketTimeoutException e) {
    respond(client, 408, "Request Timeout", "Request timeout\n");
    return;
  } catch (FrameReader.TooLarge e) {
    respond(client, 431, "Request Header Fields Too Large", "Header too large\n");
    return;
  } catch (EOFException e) {
    respond(client, 400, "Bad Request", "Incomplete request\n");
    return;
  }
  if (header == null) return;
```

Imports added in this step: java.io.EOFException.

Commands and output (book page 50):

```text
javac -d out chapter02/steps/*.java
java -cp out LoomServer
```

Commands and output (book page 50):

```text
$ (printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1 8080
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World
```

Commands and output (book page 50):

```text
$ java chapter02/steps/SlowClient.java 200
connected, sending...
sent 10 of 41 bytes, one every 200 ms
reply after 2.0 s: HTTP/1.1 408 Request Timeout
```

Commands and output (book page 50):

```text
$ curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:8080/health # started as soon as the slow client had connected
UP
answered after 1.971307 s
```

Commands and output (book page 50):

```text
$ printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 8080
HTTP/1.1 200 OK
Content-Type: text/plain; charset=utf-8
Content-Length: 12
Connection: close

Hello World
```
