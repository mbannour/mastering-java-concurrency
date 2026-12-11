# Chapter 13 — Explicit Locks and Advanced Synchronization

Every listing, command and transcript that Chapter 13 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 202)

```text
javac -d out source/*.java
javac -cp out -d out chapter13/steps/*.java
java -cp out WaitingLab
```

## WaitingLab (book page 202)

```text
$ java -cp out WaitingLab
synchronized, interrupted at 0.2 s:  got the monitor after 1.0 s
lock.tryLock():  gave up, lock busy after 0.0 s
lock.tryLock(300 ms):  gave up, timed out after 0.3 s
lock.lockInterruptibly(), interrupted at 0.2 s:  gave up, interrupted after 0.2 s
```

## The acquisition pattern (fragment) (book page 203)

```java
if (!lock.tryLock(n, TimeUnit.NANOSECONDS)) return false;  // outside the try
try {
  // ... protected work ...
} finally {
  lock.unlock();  // only if acquired
}
```

## ConditionLab (book page 204)

```text
$ java -cp out ConditionLab
if (full) await():  one slot released to two waiters: used = 2 of 1
while (full) await(): one slot released to two waiters: used = 1 of 1, one waiter still waiting
```

## Listing 13.1 ResourceRegistry.java (lines 14–36 of 41) — wait for a slot, within one deadline

Book page 205. Status: excerpt; the same lines of `source/ResourceRegistry.java`.

```java
boolean acquire(Deadline deadline) throws InterruptedException {
  long n = deadline.remaining();
  if (n == 0 || !lock.tryLock(n, TimeUnit.NANOSECONDS)) return false;
  try {
    while (used == capacity) {
      n = deadline.remaining();
      if (n == 0) return false;
      available.awaitNanos(n);
    }
    if (deadline.remaining() == 0) return false;
    used++;
    return true;
  } finally { lock.unlock(); }
}
void release() {
  lock.lock();
  try {
    if (used == 0) throw new IllegalStateException("no slots held");
    used--;
    available.signalAll();
  } finally { lock.unlock(); }
}
Snapshot snapshot() {
```

## Version 0.13: /slot-work (book page 206)

```text
java -cp out LoomServer
$ for i in 1 2 3; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:8080/slot-work & done; wait
200 after 0.1 s
200 after 0.1 s
200 after 0.2 s
```

## ReadWriteLab (book page 206)

```text
$ java -cp out ReadWriteLab
I hold the read lock.  Another thread can read:  true
                       Another thread can write: false
                       I can upgrade to write:  false
I hold the write lock. Another thread can read:  false
                       I can downgrade to read:  true
After downgrading.     Another thread can read:  true
                       Another thread can write: false
Optimistic read, nobody wrote:  still valid: true
Optimistic read, a write in between:  still valid: false
```

## Listing 13.2 AdvancedLocks.java (lines 12–20 of 41) — downgrading: no gap between writing and reading

Book page 207. Status: excerpt; the same lines of `source/AdvancedLocks.java`.

```java
long replaceAndInspect(long next) {
  lock.writeLock().lock();
  try {
    version = next;
    lock.readLock().lock();
  } finally { lock.writeLock().unlock(); }
  try { return version; }
  finally { lock.readLock().unlock(); }
}
```

## Listing 13.3 AdvancedLocks.java (lines 30–39 of 41) — read first, then ask whether it was safe

Book page 208. Status: excerpt; the same lines of `source/AdvancedLocks.java`.

```java
Pair read() {
  long s = lock.tryOptimisticRead();
  long a = x, b = y;
  if (!lock.validate(s)) {
    s = lock.readLock();
    try { a = x; b = y; }
    finally { lock.unlockRead(s); }
  }
  return new Pair(a, b);
}
```
