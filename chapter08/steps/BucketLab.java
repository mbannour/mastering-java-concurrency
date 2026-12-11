// Section 8.4: a token bucket with capacity three and two tokens a second, driven by a clock
// that this program advances by hand, so the output is exact. Written for this edition.
import java.util.concurrent.atomic.AtomicLong;

public class BucketLab {
  static final long MILLIS = 1_000_000;

  static String requests(TokenBucket bucket, int count) {
    var outcome = new StringBuilder();
    for (int i = 0; i < count; i++) outcome.append(i == 0 ? "" : " ").append(bucket.tryTake() ? "pass" : "refuse");
    return outcome.toString();
  }

  public static void main(String[] args) {
    var now = new AtomicLong();
    var bucket = new TokenBucket(3, 2, now::get);
    System.out.println("at 0 ms, five requests:      " + requests(bucket, 5));
    now.addAndGet(250 * MILLIS);
    System.out.println("250 ms later, one request:   " + requests(bucket, 1));
    now.addAndGet(250 * MILLIS);
    System.out.println("500 ms later, two requests:  " + requests(bucket, 2));
    now.addAndGet(60_000 * MILLIS);
    System.out.println("a minute later, five requests: " + requests(bucket, 5));
  }
}
