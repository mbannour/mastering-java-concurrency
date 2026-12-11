// Section 7.1: five tasks, each interrupted once after 100 ms, and whether each is still running
// half a second later. Two of them are deliberately deaf to interruption. Written for this edition.
public class InterruptLab {
  static volatile boolean labOver;

  static void sleepReturnsWhenInterrupted() {
    try { Thread.sleep(10_000); }
    catch (InterruptedException e) {
      System.out.println("   InterruptedException; flag afterwards: " + Thread.currentThread().isInterrupted());
    }
  }
  static void sleepLoopSwallows() {
    while (!labOver) {
      try { Thread.sleep(50); } catch (InterruptedException e) { /* swallowed: the request is lost */ }
    }
  }
  static void sleepLoopRestoresFlag() {
    while (true) {
      try { Thread.sleep(50); }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
    }
  }
  static void computeNeverChecks() {
    long n = 0;
    while (!labOver) n++;
  }
  static void computeChecksFlag() {
    long n = 0;
    while (!Thread.currentThread().isInterrupted()) n++;
  }

  static void run(String label, Runnable task) throws InterruptedException {
    Thread worker = Thread.ofPlatform().daemon().start(task);
    Thread.sleep(100);
    worker.interrupt();
    worker.join(500);
    System.out.printf("%-39s: %s%n", label,
        worker.isAlive() ? "STILL RUNNING 500 ms after interrupt()" : "stopped");
  }

  public static void main(String[] args) throws InterruptedException {
    run("sleeps, and returns when interrupted", InterruptLab::sleepReturnsWhenInterrupted);
    run("sleeps in a loop, and swallows it", InterruptLab::sleepLoopSwallows);
    run("sleeps in a loop, restores the flag", InterruptLab::sleepLoopRestoresFlag);
    run("computes, never checks", InterruptLab::computeNeverChecks);
    run("computes, checks the flag as it goes", InterruptLab::computeChecksFlag);
    labOver = true;
  }
}
