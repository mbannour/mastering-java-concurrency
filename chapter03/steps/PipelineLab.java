import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Two pipelined requests fed to HttpParser from memory: first with a new FrameReader for each
 * request, then with one reader for both; once delivered by one read, then cut into pieces of
 * every size. Compile it with FrameReader, HttpParser and HttpRequest. Written for this edition.
 */
public class PipelineLab {
  static final byte[] STREAM = ("GET /hello HTTP/1.1\r\nHost: localhost\r\nConnection: keep-alive\r\n\r\n"
      + "GET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
      .getBytes(StandardCharsets.US_ASCII);

  /** One stream, shared by every reader made over it, handing out at most pieceSize bytes per read. */
  static FrameReader.Source pieces(int pieceSize) {
    int[] offset = {0};
    return (target, remainingNanos) -> {
      if (offset[0] == STREAM.length) return -1;
      int n = Math.min(pieceSize, Math.min(target.length, STREAM.length - offset[0]));
      System.arraycopy(STREAM, offset[0], target, 0, n);
      offset[0] += n;
      return n;
    };
  }

  /** Reads two requests from the source and names what each read returned. */
  static String twoRequests(FrameReader.Source source, boolean readerPerRequest) {
    FrameReader reader = new FrameReader(source, 4096);
    String first = target(reader);
    if (readerPerRequest) reader = new FrameReader(source, 4096);
    return first + ", then " + target(reader);
  }

  static String target(FrameReader reader) {
    try {
      HttpRequest request = HttpParser.read(reader);
      return request == null ? "nothing (end of stream)" : request.target();
    } catch (IOException e) {
      return "a broken request (" + e.getClass().getSimpleName() + ")";
    }
  }

  public static void main(String[] args) {
    String both = "/hello, then /health";
    System.out.println("Both requests delivered by one read.");
    System.out.println("   new reader per request: " + twoRequests(pieces(STREAM.length), true));
    System.out.println("   one reader for both:    " + twoRequests(pieces(STREAM.length), false));
    int fresh = 0, shared = 0;
    for (int size = 1; size <= STREAM.length; size++) {
      if (twoRequests(pieces(size), true).equals(both)) fresh++;
      if (twoRequests(pieces(size), false).equals(both)) shared++;
    }
    System.out.println("The same stream cut into pieces of 1 to " + STREAM.length + " bytes.");
    System.out.println("   new reader per request: both requests seen in " + fresh + " of " + STREAM.length + " cases");
    System.out.println("   one reader for both:    both requests seen in " + shared + " of " + STREAM.length + " cases");
  }
}
