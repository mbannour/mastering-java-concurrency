// Reconstructed for this edition: the helpers that later test classes call, with the
// signatures used at their call sites. Part II completes this test class.
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
public class PoolTest {
  static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
  /** Polls a condition that has no event to wait on, failing after three seconds. */
  static void until(BooleanSupplier condition) throws InterruptedException {
    long start = System.nanoTime();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(3))
        throw new AssertionError("condition timeout");
      Thread.sleep(2);
    }
  }
  /** The server closed this connection without answering: end of stream, or a reset. */
  static void refused(Socket s) throws IOException {
    try { check(s.getInputStream().read() == -1, "expected closure"); }
    catch (SocketException reset) { /* a reset also closes the transport */ }
  }
  /** Everything the server sends until it closes the connection. */
  static String response(Socket s) throws IOException {
    return new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
  }
  public static void main(String[] args) {
    // Part II completes this test class
  }
}
