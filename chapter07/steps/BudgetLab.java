// Section 7.3: three stages of 150 ms each. A timeout per stage lets all three run; one shared
// 300 ms Deadline gives each stage only what the earlier ones left. Written for this edition.
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

public class BudgetLab {
  static final long STAGE_MILLIS = 150, TIMEOUT_MILLIS = 200;

  static boolean stage(long allowedNanos) throws InterruptedException {
    long work = TimeUnit.MILLISECONDS.toNanos(STAGE_MILLIS);
    TimeUnit.NANOSECONDS.sleep(Math.min(work, allowedNanos));
    return allowedNanos >= work;
  }

  public static void main(String[] args) throws InterruptedException {
    long start = System.nanoTime();
    boolean allRan = true;
    for (int i = 0; i < 3; i++) allRan &= stage(TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS));
    System.out.println("a " + TIMEOUT_MILLIS + " ms timeout per stage: "
        + (allRan ? "all three ran" : "a stage timed out") + ", "
        + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) + " ms in total");

    // Printing waits until the end, so that the first println's cost is not charged to a stage.
    var report = new StringBuilder();
    var deadline = Deadline.after(300, TimeUnit.MILLISECONDS);
    for (int i = 1; i <= 3; i++) {
      try {
        long allowed = deadline.cap(TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS));
        stage(allowed);
        report.append("one 300 ms deadline: stage ").append(i).append(" may use ")
            .append(TimeUnit.NANOSECONDS.toMillis(allowed)).append(" ms\n");
      } catch (SocketTimeoutException e) {
        report.append("one 300 ms deadline: stage ").append(i).append(" refused, no time left\n");
      }
    }
    System.out.print(report);
  }
}
