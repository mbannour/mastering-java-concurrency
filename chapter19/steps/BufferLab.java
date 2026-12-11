// The three indices of a ByteBuffer through one fill-drain-compact-clear cycle. Exact output. Written for this edition.
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
public class BufferLab {
  static void show(String step, ByteBuffer b) {
    System.out.printf("%-32s position=%-3d limit=%-3d capacity=%-3d remaining=%d%n",
        step, b.position(), b.limit(), b.capacity(), b.remaining());
  }
  public static void main(String[] args) {
    var b = ByteBuffer.allocate(16);
    show("allocate(16)", b);
    b.put("GET /h".getBytes(StandardCharsets.US_ASCII));
    show("put 6 bytes (a read from a socket)", b);
    b.flip();
    show("flip()", b);
    byte[] method = new byte[3];
    b.get(method);
    show("get 3 bytes: \"" + new String(method, StandardCharsets.US_ASCII) + "\"", b);
    b.compact();
    show("compact()", b);
    b.put("ealth".getBytes(StandardCharsets.US_ASCII));
    show("put 5 more bytes", b);
    b.clear();
    show("clear()", b);
    System.out.println("after clear(), byte 0 is still '" + (char) b.get(0) + "': clear() erases nothing");
  }
}
