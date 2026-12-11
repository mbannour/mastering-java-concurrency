// The rules of LockSupport.park: at most one permit per thread; an early unpark is not lost; permits
// do not add up; interruption makes park return without an exception. Returning from park proves
// nothing, so whoever parks must re-test what it was waiting for. Waits are capped at 200 ms.
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public class ParkLab {
  static final long CAP_NANOS = TimeUnit.MILLISECONDS.toNanos(200);

  public static void main(String[] args) {
    System.out.println("park with no permit:          returned after about " + timedPark() + " ms");

    LockSupport.unpark(Thread.currentThread());
    System.out.println("unpark first, then park:      returned after about " + timedPark() + " ms");

    LockSupport.unpark(Thread.currentThread());
    LockSupport.unpark(Thread.currentThread());
    timedPark();
    System.out.println("unpark twice, then park twice: the second returned after about " + timedPark() + " ms");

    Thread.currentThread().interrupt();
    long millis = timedPark();
    boolean stillInterrupted = Thread.currentThread().isInterrupted();
    Thread.interrupted();
    System.out.println("interrupted, then park:       returned after about " + millis
        + " ms, no exception, interrupt flag still " + stillInterrupted);
  }

  /** Parks for at most CAP_NANOS and returns the time it took, rounded to tens of milliseconds. */
  static long timedPark() {
    long start = System.nanoTime();
    LockSupport.parkNanos(CAP_NANOS);
    long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    return Math.round(millis / 10.0) * 10;
  }
}
