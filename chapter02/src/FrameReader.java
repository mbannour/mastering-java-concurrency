import java.io.*;
import java.net.*;
import java.util.Arrays;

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
  static FrameReader socket(Socket socket) throws IOException {
    InputStream in = socket.getInputStream();


       return new FrameReader((b, left) -> {
         long ms = 1 + (left - 1) / 1_000_000;
         socket.setSoTimeout((int)Math.min(Integer.MAX_VALUE, ms));
         return in.read(b);
       }, 4096);
     }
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
