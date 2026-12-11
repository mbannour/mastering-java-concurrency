// Three models computed, not measured: Amdahl's Law, Little's Law, and what a closed-loop load
// generator records when the server stalls (coordinated omission). Every number is exact arithmetic.
// Written for this edition from Chapter 16. Author review required.
import java.util.Locale;

public class ModelLab {
  public static void main(String[] args) {
    System.out.println("Amdahl's Law: speedup on N execution units");
    System.out.printf(Locale.ROOT, "%-14s%8s%8s%8s%8s%8s%n", "   serial part", "N=2", "N=4", "N=8", "N=64", "limit");
    for (double serial : new double[]{0.20, 0.05}) {
      System.out.printf(Locale.ROOT, "%7s       %8.2f%8.2f%8.2f%8.2f%8.1f%n", Math.round(serial * 100) + "%",
          amdahl(serial, 2), amdahl(serial, 4), amdahl(serial, 8), amdahl(serial, 64), 1 / serial);
    }
    System.out.println();
    System.out.println("Little's Law: requests inside = rate x time inside");
    for (int millis : new int[]{50, 200}) {
      System.out.printf(Locale.ROOT, "   200 requests/s x %d ms = %d requests inside on average%n",
          millis, Math.round(200 * millis / 1000.0));
    }
    System.out.println();
    System.out.println("A 1 s stall, intended load one request every 10 ms for 2 s");
    System.out.println("   client waits for each reply:  " + summary(closedLoop()));
    System.out.println("   measured from when each was due: " + summary(openLoop()));
  }

  static double amdahl(double serial, int units) { return 1 / (serial + (1 - serial) / units); }

  static final long INTERVAL = 10, DURATION = 2000, SERVICE = 1, STALL_FROM = 1000, STALL_TO = 2000;

  /** When a request sent at {@code sent} is answered: one millisecond, unless the server is stalled. */
  static long answered(long sent) {
    return (sent >= STALL_FROM && sent < STALL_TO ? STALL_TO : sent) + SERVICE;
  }

  /** The client sends the next request at its due time, or when the previous reply arrives if later. */
  static long[] closedLoop() {
    var samples = new java.util.ArrayList<Long>();
    long free = 0;
    for (long due = 0; due < DURATION; due += INTERVAL) {
      if (due < free) continue;
      long done = answered(due);
      samples.add(done - due);
      free = done;
    }
    return samples.stream().mapToLong(Long::longValue).toArray();
  }

  /** Every request is sent on schedule and timed from its due time. */
  static long[] openLoop() {
    long[] samples = new long[(int) (DURATION / INTERVAL)];
    for (int i = 0; i < samples.length; i++) samples[i] = answered(i * INTERVAL) - i * INTERVAL;
    return samples;
  }

  static String summary(long[] samples) {
    return samples.length + " samples, p50 " + PerformanceLab.percentile(samples, .5) + " ms, p90 "
        + PerformanceLab.percentile(samples, .9) + " ms, p99 " + PerformanceLab.percentile(samples, .99) + " ms";
  }
}
