// Section 8.1: ten permits guard a dependency that fails on every tenth call. Releasing on the
// line after the call leaks a permit per failure; releasing in finally does not; and a release
// with nothing acquired quietly adds capacity. Written for this edition.
import java.util.concurrent.Semaphore;

public class SemaphoreLab {
  static final int PERMITS = 10, CALLS = 200;

  static void dependency(int call) {
    if (call % 10 == 0) throw new IllegalStateException("dependency failed on call " + call);
  }

  interface Caller { void call(Semaphore permits, int call); }

  static void releaseOnNextLine(Semaphore permits, int call) {
    dependency(call);
    permits.release();
  }

  static void releaseInFinally(Semaphore permits, int call) {
    try {
      dependency(call);
    } finally {
      permits.release();
    }
  }

  static String run(Caller caller) {
    var permits = new Semaphore(PERMITS);
    int refused = 0, dependencyCalls = 0;
    for (int i = 0; i < CALLS; i++) {
      if (!permits.tryAcquire()) { refused++; continue; }
      try { caller.call(permits, ++dependencyCalls); }
      catch (IllegalStateException failed) { /* the caller sees the failure; the permit is the question */ }
    }
    return permits.availablePermits() + " of " + PERMITS + " permits left after " + CALLS
        + " calls, " + refused + " calls refused";
  }

  public static void main(String[] args) {
    System.out.println("release on the next line: " + run(SemaphoreLab::releaseOnNextLine));
    System.out.println("release in finally:       " + run(SemaphoreLab::releaseInFinally));
    var two = new Semaphore(2);
    two.release();
    System.out.println("release() with nothing acquired: " + two.availablePermits()
        + " permits in a semaphore created with 2");
  }
}
