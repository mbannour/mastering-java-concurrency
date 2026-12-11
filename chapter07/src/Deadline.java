import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;
/** Monotonic elapsed-time budget, shared by successive operations. */
record Deadline(long start, long budget) {
  static Deadline after(long duration, TimeUnit unit) {
    if (duration <= 0) throw new IllegalArgumentException();
    return new Deadline(System.nanoTime(), unit.toNanos(duration));
  }
  long remaining() { return Math.max(0, budget - (System.nanoTime()-start)); }
  long cap(long stageBudget) throws SocketTimeoutException {
    long n = Math.min(stageBudget, remaining());
    if (n <= 0) throw new SocketTimeoutException("deadline exceeded");
    return n;
  }
}
