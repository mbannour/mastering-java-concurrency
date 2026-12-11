# Chapter 15 — Deadlocks, Livelocks, Starvation and Liveness

Every listing, command and transcript that Chapter 15 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 226)

```text
javac -d out source/*.java
javac -cp out -d out chapter15/steps/*.java
java -cp out DeadlockLab
```

## DeadlockLab (book page 226)

```text
$ java -cp out DeadlockLab
platform threads, one second later: A alive true, B alive true, balances 1000 / 1000
   the JVM's deadlock detector reports: transfer-A waits for a lock owned by transfer-B
   the JVM's deadlock detector reports: transfer-B waits for a lock owned by transfer-A
virtual threads, one second later: A alive true, B alive true, balances 1000 / 1000
   the JVM's deadlock detector reports: nothing
```

## Listing 15.1 OrderedLedger.java (lines 7–23 of 32) — lock 0, then lock 1, whichever way the money goes

Book page 228. Status: excerpt; the same lines of `source/OrderedLedger.java`.

```java
boolean transfer(int from, int to, long amount, Deadline d) throws InterruptedException {
  if (from < 0 || from > 1 || to < 0 || to > 1 || from == to || amount <= 0)
    throw new IllegalArgumentException();
  long n = d.remaining();
  if (n == 0 || !locks[0].tryLock(n, TimeUnit.NANOSECONDS)) return false;
  try {
    n = d.remaining();
    if (n == 0 || !locks[1].tryLock(n, TimeUnit.NANOSECONDS)) return false;
    try {
      if (d.remaining() == 0 || balance[from] < amount) return false;
      balance[from] -= amount;
      balance[to] += amount;
      return true;
    } finally { locks[1].unlock(); }
  } finally { locks[0].unlock(); }
}
record Snapshot(long first, long second) {}
```

## OrderLab (book page 228)

```text
java -cp out OrderLab

$ java -cp out OrderLab
both threads finished all 200000 attempts: true
   62810 moved a unit, the others found the source account empty; balances 0 + 2000 = 2000
```

## StarvedPoolLab (book page 229)

```text
java -cp out StarvedPoolLab

$ java -cp out StarvedPoolLab
outer waited 500 ms for inner and gave up; inner had started: false; deadlock detector reports: nothing
with a second worker: inner returned 42
```

## LivelockLab (book page 230)

```text
java -cp out LivelockLab

$ java -cp out LivelockLab
opposite order, retry in step: 2000 attempts, 0 completed, nobody ever blocked
same order, retry in step:     2000 attempts, 1000 completed, nobody ever blocked
```

## Collecting evidence from a running JVM (suggested operational exercise; not executed) (book page 231)

```text
jcmd -l
jcmd PID Thread.print -l
jcmd PID Thread.dump_to_file -format=json threads.json
jcmd PID JFR.start name=liveness duration=60s filename=liveness.jfr
```

## Version 0.15: the ledger routes (book page 231)

```text
java -cp out LoomServer

$ curl -s -X POST http://127.0.0.1:8080/ledger/forward
Transferred
$ curl -s -X POST http://127.0.0.1:8080/ledger/reverse
Transferred
$ curl -s -X POST http://127.0.0.1:8080/ledger/forward
Transferred
$ curl -s http://127.0.0.1:8080/ledger
Snapshot[first=999, second=1001]
```
