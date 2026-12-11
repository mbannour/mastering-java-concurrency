// Deliberately insufficient (first half): one stopwatch around one call measures whichever state the
// JVM happened to be in. The second half summarises a hundred request times four ways with
// PerformanceLab.percentile. Written for this edition from Chapter 16. Author review required.
import java.util.Arrays;
import java.util.Locale;

public class MeasureLab {
  static final int[] DATA = new int[10_000];

  static long checksum(int[] values) {
    long sum = 0;
    for (int i = 0; i < values.length; i++) sum = 31 * sum + values[i] * (long) (i | 1);
    return sum;
  }

  public static void main(String[] args) {
    for (int i = 0; i < DATA.length; i++) DATA[i] = i % 97;
    long expected = 0;
    for (int i = 0; i < DATA.length; i++) expected = 31 * expected + DATA[i] * (long) (i | 1);

    long begin = System.nanoTime();
    long first = checksum(DATA);
    long cold = System.nanoTime() - begin;
    boolean correct = first == expected;
    for (int i = 0; i < 20_000; i++) correct &= checksum(DATA) == expected;
    begin = System.nanoTime();
    long last = checksum(DATA);
    long warm = System.nanoTime() - begin;
    correct &= last == expected;

    System.out.printf(Locale.ROOT, "the first call took %.1f microseconds%n", cold / 1e3);
    System.out.printf(Locale.ROOT, "the same call, after 20000 more, took %.1f microseconds%n", warm / 1e3);
    System.out.printf(Locale.ROOT, "the first call was slower by a factor of %d (checksum %b)%n",
        Math.round((double) cold / Math.max(1, warm)), correct);
    System.out.println();
    for (int slow : new int[]{5, 2, 1}) summarise(slow);
  }

  static void summarise(int slow) {
    long[] millis = new long[100];
    Arrays.fill(millis, 10);
    for (int i = 0; i < slow; i++) millis[i * 17] = 1000;
    double mean = Arrays.stream(millis).average().orElseThrow();
    System.out.printf(Locale.ROOT, "%d of 100 requests take 1000 ms, the rest 10 ms: mean %.1f, median %d, p95 %d, p99 %d%n",
        slow, mean, PerformanceLab.percentile(millis, .5), PerformanceLab.percentile(millis, .95),
        PerformanceLab.percentile(millis, .99));
  }
}
