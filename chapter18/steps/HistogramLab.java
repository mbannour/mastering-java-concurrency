// Why a metric keeps six counters instead of every latency, and what the counters cannot tell you.
// Uses DispatchTelemetry.record directly. Every line is exact. Written for this edition from Chapter 18.
// Author review required.
import java.util.Arrays;
import java.util.Locale;

public class HistogramLab {
  static final long MS = 1_000_000L;
  static final long[] LIMITS_MS = {10, 50, 100, 500, 1000};

  public static void main(String[] args) {
    long samples = 2000L * 60 * 60 * 24;
    System.out.printf(Locale.ROOT, "keeping every latency: 2000 requests/s for a day = %,d samples = %,d MB as a long[]%n",
        samples, samples * Long.BYTES / 1_000_000);
    System.out.println("keeping six counters:  " + 6 * Long.BYTES + " bytes, on any day");
    System.out.println();

    var boundary = new DispatchTelemetry(line -> { });
    boundary.record(10 * MS, 200);
    boundary.record(10 * MS + 1, 200);
    System.out.println("10 ms exactly, and 10 ms + 1 ns: " + Arrays.toString(boundary.snapshot().buckets()));

    var telemetry = new DispatchTelemetry(line -> { });
    long[] truth = new long[100];
    int n = 0;
    for (int i = 0; i < 95; i++) { telemetry.record(4 * MS, 200); truth[n++] = 4; }
    for (int i = 0; i < 3; i++) { telemetry.record(180 * MS, 200); truth[n++] = 180; }
    for (int i = 0; i < 2; i++) { telemetry.record(420 * MS, 500); truth[n++] = 420; }
    var s = telemetry.snapshot();
    System.out.println("95 x 4 ms, 3 x 180 ms, 2 x 420 ms (failed): " + Arrays.toString(s.buckets())
        + " completed=" + s.completed() + " failed=" + s.failed());
    System.out.println("the 99th percentile is somewhere in the bucket " + bucketHolding(s, .99)
        + " (the true value was " + PerformanceLab.percentile(truth, .99) + " ms)");
  }

  /** The bucket that contains the nearest-rank percentile: all a histogram can say about it. */
  static String bucketHolding(DispatchTelemetry.Snapshot s, double p) {
    long rank = (long) Math.ceil(p * s.completed()), seen = 0;
    long[] buckets = s.buckets();
    for (int i = 0; i < buckets.length; i++) {
      seen += buckets[i];
      if (seen >= rank) {
        String low = i == 0 ? "0" : String.valueOf(LIMITS_MS[i - 1]);
        return i < LIMITS_MS.length ? low + "-" + LIMITS_MS[i] + " ms" : "above " + low + " ms";
      }
    }
    throw new IllegalStateException("empty histogram");
  }
}
