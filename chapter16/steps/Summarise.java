// Reduces the raw CSV that PerformanceLab prints to lowest, median and highest of each configuration's
// three trials. It reports ranges and makes no claim about which configuration is faster.
// Written for this edition from Chapter 16. Author review required.
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Summarise {
  public static void main(String[] args) throws Exception {
    var reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    String environment = reader.readLine();
    if (environment == null) throw new IllegalArgumentException("no input");
    Map<String, List<Double>> rows = new LinkedHashMap<>();
    for (String line; (line = reader.readLine()) != null; ) {
      String[] f = line.split(",");
      if (f[0].equals("AtomicLong") || f[0].equals("LongAdder")) {
        add(rows, String.format(Locale.ROOT, "%-10s %d threads   M ops/s", f[0], Integer.parseInt(f[1])),
            Double.parseDouble(f[5]) / 1e6);
      } else if (f[0].equals("health")) {
        String config = String.format(Locale.ROOT, "/health    %d workers   req/s", Integer.parseInt(f[1]));
        add(rows, config, Double.parseDouble(f[6]));
        add(rows, config + "\np99", Double.parseDouble(f[9]));
      }
    }
    System.out.println(environment);
    System.out.printf(Locale.ROOT, "%-30s%9s%9s%9s%n", "three trials each", "lowest", "median", "highest");
    rows.forEach((key, values) -> {
      if (values.size() != 3) throw new IllegalArgumentException(key + ": expected three trials");
      values.sort(null);
      String label = key.endsWith("\np99") ? String.format(Locale.ROOT, "%30s", "p99 ms   ") : key;
      System.out.printf(Locale.ROOT, "%-30s%9.1f%9.1f%9.1f%n", label, values.get(0), values.get(1), values.get(2));
    });
  }

  static void add(Map<String, List<Double>> rows, String key, double value) {
    rows.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
  }
}
