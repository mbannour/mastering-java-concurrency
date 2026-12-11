import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Runs FrameReader through the cases a socket cannot be relied on to produce: every way of
 * cutting a stream, a header that exactly fills the limit, the two kinds of end, and a slow
 * read under a short budget. Compile it with FrameReader.java. Written for this edition.
 */
public class FrameLab {
  static final long BUDGET = 1_000_000_000L;

  /** A source that hands out the bytes in pieces of at most pieceSize. */
  static FrameReader.Source pieces(byte[] bytes, int pieceSize) {
    int[] offset = {0};
    return (target, remainingNanos) -> {
      if (offset[0] == bytes.length) return -1;
      int n = Math.min(pieceSize, Math.min(target.length, bytes.length - offset[0]));
      System.arraycopy(bytes, offset[0], target, 0, n);
      offset[0] += n;
      return n;
    };
  }

  static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

  public static void main(String[] args) throws Exception {
    byte[] first = ascii("POST /echo HTTP/1.1\r\nHost: localhost\r\nContent-Length: 3\r\n\r\n");
    byte[] body = ascii("abc");
    byte[] second = ascii("GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n");
    byte[] stream = new byte[first.length + body.length + second.length];
    System.arraycopy(first, 0, stream, 0, first.length);
    System.arraycopy(body, 0, stream, first.length, body.length);
    System.arraycopy(second, 0, stream, first.length + body.length, second.length);
    int same = 0;
    for (int size = 1; size <= stream.length; size++) {
      var reader = new FrameReader(pieces(stream, size), 16);
      boolean ok = Arrays.equals(reader.header(256, BUDGET), first)
          && Arrays.equals(reader.body(3, 16, BUDGET), body)
          && Arrays.equals(reader.header(256, BUDGET), second)
          && reader.header(256, BUDGET) == null;
      if (ok) same++;
    }
    System.out.println("header, 3-byte body, header, clean end: " + same + " of " + stream.length
        + " fragmentations gave the same frames");

    byte[] exact = ascii("GET / HTTP/1.1\r\nHost: x\r\n\r\n");
    System.out.println("header of " + exact.length + " bytes, limit " + exact.length + ": "
        + outcome(exact, exact.length));
    System.out.println("header of " + exact.length + " bytes, limit " + (exact.length - 1) + ": "
        + outcome(exact, exact.length - 1));
    System.out.println("end of stream before any byte: " + outcome(new byte[0], 256));
    System.out.println("end of stream inside a header: " + outcome(ascii("GET / HTTP/1.1\r\n"), 256));

    FrameReader.Source slow = (target, remainingNanos) -> {
      try {
        Thread.sleep(30);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException("interrupted", e);
      }
      target[0] = 'G';
      return 1;
    };
    try {
      new FrameReader(slow, 16).header(256, 20_000_000L);
      System.out.println("a read that outlasts a 20 ms budget: accepted");
    } catch (SocketTimeoutException e) {
      System.out.println("a read that outlasts a 20 ms budget: SocketTimeoutException");
    }
  }

  static String outcome(byte[] bytes, int limit) throws IOException {
    try {
      byte[] header = new FrameReader(pieces(bytes, bytes.length + 1), 4096).header(limit, BUDGET);
      return header == null ? "null (a clean end)" : "accepted";
    } catch (FrameReader.TooLarge e) {
      return "TooLarge";
    } catch (EOFException e) {
      return "EOFException (" + e.getMessage() + ")";
    }
  }
}
