import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Step 5: a reader that keeps its buffer, so bytes read ahead survive from one call to the next.
 * Leaves undone: the time budget of Step 2, the difference between a clean end and a client
 * that vanished mid-request, and bodies. Written for this edition.
 */
public class Step5Reader {
  /** Where bytes come from: put some here and say how many, or -1 at end of stream. */
  interface Source {
    int read(byte[] target) throws IOException;
  }

  static final int MAX_HEADER_BYTES = 8192;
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

  /** A source that hands out the bytes in pieces of at most pieceSize, so the test picks the cuts. */
  static Source pieces(byte[] bytes, int pieceSize) {
    int[] offset = {0};
    return target -> {
      if (offset[0] == bytes.length) return -1;
      int n = Math.min(pieceSize, Math.min(target.length, bytes.length - offset[0]));
      System.arraycopy(bytes, offset[0], target, 0, n);
      offset[0] += n;
      return n;
    };
  }

  public static void main(String[] args) throws IOException {
    String first = "GET /first HTTP/1.1\r\nHost: localhost\r\n\r\n";
    String second = "GET /second HTTP/1.1\r\nHost: localhost\r\n\r\n";
    byte[] firstBytes = first.getBytes(StandardCharsets.US_ASCII);
    byte[] secondBytes = second.getBytes(StandardCharsets.US_ASCII);
    byte[] bytes = (first + second).getBytes(StandardCharsets.US_ASCII);

    System.out.println("Everything in one read:");
    Reader whole = new Reader(pieces(bytes, bytes.length));
    System.out.println("  first call : " + describe(whole.header(MAX_HEADER_BYTES)));
    System.out.println("  second call: " + describe(whole.header(MAX_HEADER_BYTES)));
    System.out.println("  third call : " + describe(whole.header(MAX_HEADER_BYTES)));

    System.out.println("Cut into pieces of 1, 2, 3 ... " + bytes.length + " bytes:");
    int same = 0;
    for (int size = 1; size <= bytes.length; size++) {
      Reader reader = new Reader(pieces(bytes, size));
      boolean firstSeen = Arrays.equals(reader.header(MAX_HEADER_BYTES), firstBytes);
      boolean secondSeen = Arrays.equals(reader.header(MAX_HEADER_BYTES), secondBytes);
      boolean cleanEnd = reader.header(MAX_HEADER_BYTES) == null;
      if (firstSeen && secondSeen && cleanEnd) same++;
    }
    System.out.println("  " + same + " of " + bytes.length + " ways gave the same two requests.");
  }

  static String describe(byte[] header) {
    if (header == null) return "nothing. End of stream.";
    String text = new String(header, StandardCharsets.US_ASCII);
    return text.lines().findFirst().orElse("") + "  (" + header.length + " bytes)";
  }
}
