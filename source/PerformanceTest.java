// Reconstructed for this edition from Chapter 16; not printed in full in the book. Author review required.
public class PerformanceTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  public static void main(String[] args) throws Exception {
    long[] values = {40, 10, 30, 20};
    check(PerformanceLab.percentile(values, .5) == 20, "p50 of four");
    check(PerformanceLab.percentile(values, .95) == 40, "p95 of four");
    check(PerformanceLab.percentile(values, 1) == 40, "p100 is the maximum");
    check(values[0] == 40 && values[1] == 10 && values[2] == 30 && values[3] == 20, "input untouched");
    long[] hundred = new long[100];
    java.util.Arrays.fill(hundred, 10);
    hundred[99] = 1000;
    check(PerformanceLab.percentile(hundred, .99) == 10 && PerformanceLab.percentile(hundred, 1) == 1000,
        "one slow request in a hundred is invisible at p99");
    for (double invalid : new double[]{0, -0.5, 1.01, Double.NaN}) {
      try {
        PerformanceLab.percentile(values, invalid);
        throw new AssertionError("accepted p=" + invalid);
      } catch (IllegalArgumentException expected) { }
    }
    try {
      PerformanceLab.percentile(new long[0], .5);
      throw new AssertionError("accepted an empty sample");
    } catch (IllegalArgumentException expected) { }
    System.out.println("PASS nearest-rank percentiles and input preservation");
    for (int workers : new int[]{1, 4})
      for (boolean striped : new boolean[]{false, true}) {
        var r = PerformanceLab.counter(workers, 10000, striped);
        check(r.count() == workers * 10000L && r.elapsed() > 0, "exact counter total");
      }
    System.out.println("PASS counter lab exact totals");
    var r = PerformanceLab.http(2, 4, 10);
    check(r.count() == 40 && r.samples().length == 40 && r.elapsed() > 0, "every request answered");
    check(PerformanceLab.percentile(r.samples(), .99) >= PerformanceLab.percentile(r.samples(), .5),
        "percentiles ordered");
    System.out.println("PASS TCP performance lab complete responses and cleanup");
  }
}
