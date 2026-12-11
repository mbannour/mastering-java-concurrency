# Chapter 14 — Atomic Operations, CAS, AQS and the Java Memory Model

Every listing, command and transcript that Chapter 14 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 214)

```text
javac -d out source/*.java
javac -cp out -d out chapter14/steps/*.java
java -cp out AbaLab
```

## AbaLab (book page 214)

```text
$ java -cp out AbaLab
AtomicReference:  compareAndSet(A, C) after A -> B -> A: true
AtomicStampedReference: compareAndSet(A, C, stamp 0) when the stamp is 2: false
two threads read 10: CAS(10, 11) -> true, CAS(10, 12) -> false, value 11
```

## Listing 14.1 SpinLab.java (lines 14–21 of 70) — deliberately insufficient: a lock that only spins

Book page 215. Status: excerpt; the same lines of `chapter14/steps/SpinLab.java`.

```java
static final class SpinLock {
  private final AtomicBoolean held = new AtomicBoolean();
  final AtomicLong attempts = new AtomicLong();
  void lock() {
    while (!held.compareAndSet(false, true)) attempts.incrementAndGet();
  }
  void unlock() { held.set(false); }
}
```

## SpinLab (book page 216)

```text
$ java -cp out SpinLab
SpinLock:  while waiting 500 ms the waiter was RUNNABLE, made 33 million attempts and used 497 ms of CPU
AdmissionGate: while waiting 500 ms the waiter was TIMED_WAITING and used 0 ms of CPU
```

## ParkLab (book page 216)

```text
$ java -cp out ParkLab
park with no permit:  returned after about 200 ms
unpark first, then park:  returned after about 0 ms
unpark twice, then park twice:  the second returned after about 200 ms
interrupted, then park:  returned after about 0 ms, no exception, interrupt flag still true
```

## Listing 14.2 AdmissionGate.java (lines 16–34 of 36) — the policy: two methods

Book page 218. Status: excerpt; the same lines of `source/AdmissionGate.java`.

```java
private static final class Sync extends AbstractQueuedSynchronizer {
  private static final long serialVersionUID = 1L;
  private final int capacity;
  Sync(int n) { capacity = n; setState(n); }
  protected int tryAcquireShared(int n) {
    for (;;) {
      int old = getState(), next = old - n;
      if (next < 0) return -1;
      if (compareAndSetState(old, next)) return next;
    }
  }
  protected boolean tryReleaseShared(int n) {
    for (;;) {
      int old = getState();
      if (n > capacity - old) throw new IllegalStateException("over-release");
      if (compareAndSetState(old, old+n)) return true;
    }
  }
  int getAvailable() { return getState(); }
```

## Listing 14.3 AdmissionGate.java (lines 8–15 of 36) — the public face

Book page 218. Status: excerpt; the same lines of `source/AdmissionGate.java`.

```java
boolean acquire(Deadline d) throws InterruptedException {
  long n = d.remaining();
  if (n == 0 || !sync.tryAcquireSharedNanos(1, n)) return false;
  if (d.remaining() == 0) { release(); return false; }
  return true;
}
void release() { sync.releaseShared(1); }
int available() { return sync.getAvailable(); }
```

## GateLab (book page 219)

```text
$ java -cp out GateLab
first acquire:  true, second: true, available 0
third, with 100 ms to wait: false after about 100 ms
after one release, third: true
a release too many: IllegalStateException: over-release
8 threads x 10000 passes: most inside at once 2, available afterwards 2
```

## Version 0.14: /gate-work (book page 219)

```text
java -cp out LoomServer
$ for i in 1 2 3; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:8080/gate-work & done; wait
200 after 0.1 s
200 after 0.1 s
200 after 0.2 s
$ curl -s http://127.0.0.1:8080/gate-stats
available=2
```

## VarHandle release/acquire publication (illustration; not executed in this edition) (book page 220)

```java
private int payload;
private boolean ready;
// READY is a VarHandle for the field 'ready'.
void publish() { payload = 42; READY.setRelease(this, true); }
int read()  { return (boolean) READY.getAcquire(this) ? payload : -1; }
```
