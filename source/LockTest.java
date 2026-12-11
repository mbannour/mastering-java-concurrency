// Reconstructed for this edition from Chapter 13; not printed in full in the book. Author review required.
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

public class LockTest {
  static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

  static Deadline budget() { return Deadline.after(5, TimeUnit.SECONDS); }

  static ExecutorService executor(boolean virtual) {
    return virtual ? Executors.newVirtualThreadPerTaskExecutor() : Executors.newFixedThreadPool(8);
  }

  static String kind(boolean virtual) { return virtual ? "virtual" : "platform"; }

  static void registry(boolean virtual) throws Exception {
    var registry = new ResourceRegistry(1);
    check(registry.acquire(budget()), "first slot");
    try (var executor = executor(virtual)) {
      var timedOut = executor.submit(() -> registry.acquire(Deadline.after(30, TimeUnit.MILLISECONDS)));
      check(!timedOut.get(3, TimeUnit.SECONDS), "a full registry refuses after the deadline");
      var entered = new CountDownLatch(1);
      var waiter = executor.submit(() -> {
        entered.countDown();
        if (!registry.acquire(budget())) return false;
        try { return registry.snapshot().used() == 1; }
        finally { registry.release(); }
      });
      check(entered.await(3, TimeUnit.SECONDS), "waiter started");
      registry.release();
      check(waiter.get(3, TimeUnit.SECONDS), "a release wakes the waiter");
      var jobs = new ArrayList<Future<?>>();
      for (int i = 0; i < 100; i++) jobs.add(executor.submit(() -> {
        check(registry.acquire(budget()), "contended acquisition within budget");
        try { check(registry.snapshot().used() == 1, "capacity exceeded"); }
        finally { registry.release(); }
        return null;
      }));
      for (var job : jobs) job.get(10, TimeUnit.SECONDS);
    }
    check(registry.snapshot().used() == 0, "every slot returned");
    try {
      registry.release();
      throw new AssertionError("release with nothing held");
    } catch (IllegalStateException expected) { }
    check(registry.acquire(budget()), "recovered");
    registry.release();
    System.out.println("PASS timed slot admission, wakeup and recovery: " + kind(virtual));
  }

  static void interruptible(boolean virtual) throws Exception {
    var factory = virtual ? Thread.ofVirtual().factory() : Thread.ofPlatform().factory();
    var lock = new ReentrantLock();
    var started = new CountDownLatch(1);
    var interrupted = new CompletableFuture<Boolean>();
    lock.lock();
    try {
      var waiter = factory.newThread(() -> {
        started.countDown();
        try {
          lock.lockInterruptibly();
          try { interrupted.complete(false); } finally { lock.unlock(); }
        } catch (InterruptedException e) { interrupted.complete(true); }
      });
      waiter.start();
      check(started.await(3, TimeUnit.SECONDS), "waiter started");
      waiter.interrupt();
      check(interrupted.get(3, TimeUnit.SECONDS), "lockInterruptibly gave up on interruption");
      waiter.join();
    } finally { lock.unlock(); }

    var registry = new ResourceRegistry(1);
    check(registry.acquire(budget()), "slot taken");
    var slotStarted = new CountDownLatch(1);
    var slotInterrupted = new CompletableFuture<Boolean>();
    var slotWaiter = factory.newThread(() -> {
      slotStarted.countDown();
      try {
        if (registry.acquire(budget())) registry.release();
        slotInterrupted.complete(false);
      } catch (InterruptedException e) { slotInterrupted.complete(true); }
    });
    slotWaiter.start();
    check(slotStarted.await(3, TimeUnit.SECONDS), "slot waiter started");
    slotWaiter.interrupt();
    check(slotInterrupted.get(3, TimeUnit.SECONDS), "registry wait ends on interruption");
    slotWaiter.join();
    check(registry.snapshot().used() == 1, "interrupted waiter took no slot");
    registry.release();
    System.out.println("PASS interruptible acquisition: " + kind(virtual));
  }

  static void readers(boolean virtual) throws Exception {
    var catalog = new AdvancedLocks.Catalog();
    var coordinates = new AdvancedLocks.Coordinates();
    try (var executor = executor(virtual)) {
      var start = new CountDownLatch(1);
      var jobs = new ArrayList<Future<?>>();
      for (int w = 0; w < 4; w++) jobs.add(executor.submit(() -> {
        start.await();
        for (int i = 1; i <= 2000; i++) {
          check(catalog.replaceAndInspect(i) == i, "downgrade let another writer in");
          coordinates.write(i);
        }
        return null;
      }));
      for (int r = 0; r < 4; r++) jobs.add(executor.submit(() -> {
        start.await();
        for (int i = 0; i < 5000; i++) {
          var pair = coordinates.read();
          check(pair.x() == -pair.y(), "optimistic read returned a mixture: " + pair);
          check(catalog.read() >= 0, "catalog read");
        }
        return null;
      }));
      start.countDown();
      for (var job : jobs) job.get(20, TimeUnit.SECONDS);
    }
    check(catalog.read() >= 1 && catalog.read() <= 2000, "catalog holds a written version");
    System.out.println("PASS downgrade and optimistic snapshots: " + kind(virtual));
  }

  static Router slotRouter() {
    var locks = new LockRoutes();
    return new Router.Builder()
        .add("GET", "/slot-work", locks::work)
        .add("GET", "/slot-stats", r -> locks.stats())
        .build();
  }

  static void slotWorkOverTcp() throws Exception {
    FutureTask<Void> loop;
    try (var server = new ManagedServer(0, slotRouter())) {
      loop = new FutureTask<Void>(() -> { server.run(); return null; });
      Thread.ofPlatform().daemon().start(loop);
      for (int i = 0; i < 3; i++) {
        String work = CacheTest.request(server, "/slot-work");
        check(work.startsWith("HTTP/1.1 200 ") && work.endsWith("Slot processed"), "slot work " + i);
      }
      check(CacheTest.request(server, "/slot-stats").contains("used=0"), "slots returned");
    }
    loop.get(5, TimeUnit.SECONDS);
    System.out.println("PASS real TCP slot work and recovery");
  }

  public static void main(String[] args) throws Exception {
    for (boolean virtual : new boolean[] {false, true}) {
      registry(virtual);
      interruptible(virtual);
      readers(virtual);
    }
    slotWorkOverTcp();
  }
}
