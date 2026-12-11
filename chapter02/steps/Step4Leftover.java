import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Step 4: two requests in one stream, read with the header scan of Step 3.
 * Leaves undone: the second request is read ahead into a local array and lost.
 * Written for this edition.
 */
public class Step4Leftover {
  static final int MAX_HEADER_BYTES = 8192;

  /** The scan of Step 3, reading from any InputStream, without the time budget. */
  static byte[] readHeader(InputStream in) throws IOException {
    byte[] header = new byte[MAX_HEADER_BYTES];
    byte[] chunk = new byte[4096];
    int size = 0;
    int tail = 0;
    while (true) {
      int n = in.read(chunk);
      if (n < 0) return null;
      for (int i = 0; i < n; i++) {
        if (size == MAX_HEADER_BYTES) throw new IOException("header too large");
        header[size++] = chunk[i];
        tail = (tail << 8) | (chunk[i] & 255);
        if (tail == 0x0d0a0d0a) return Arrays.copyOf(header, size);
      }
    }
  }

  public static void main(String[] args) throws IOException {
    String first = "GET /first HTTP/1.1\r\nHost: localhost\r\n\r\n";
    String second = "GET /second HTTP/1.1\r\nHost: localhost\r\n\r\n";
    byte[] bytes = (first + second).getBytes(StandardCharsets.US_ASCII);
    InputStream in = new ByteArrayInputStream(bytes);
    System.out.println("The stream holds 2 requests, " + bytes.length + " bytes.");
    System.out.println("first call : " + describe(readHeader(in)));
    System.out.println("second call: " + describe(readHeader(in)));
  }

  static String describe(byte[] header) {
    if (header == null) return "nothing. End of stream.";
    String text = new String(header, StandardCharsets.US_ASCII);
    return text.lines().findFirst().orElse("") + "  (" + header.length + " bytes)";
  }
}
