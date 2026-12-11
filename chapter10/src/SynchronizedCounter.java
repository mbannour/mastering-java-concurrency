  final class SynchronizedCounter {
    private long count;
    synchronized void increment() { count++; }
    synchronized long count() { return count; }
  }
