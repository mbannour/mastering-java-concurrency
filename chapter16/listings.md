# Chapter 16 — Performance, Scalability and Contention

Every listing, command and transcript that Chapter 16 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`. Timings are
properties of the recording machine; only the arithmetic lines are exact.

## Compiling and running the chapter's programs (book page 236)

```text
javac -d out source/*.java
javac -cp out -d out chapter16/steps/*.java
java -cp out MeasureLab
```

## MeasureLab (book page 236)

```text
$ java -cp out MeasureLab
the first call took 102.5 microseconds
the same call, after 20000 more, took 5.8 microseconds
the first call was slower by a factor of 17 (checksum true)

5 of 100 requests take 1000 ms, the rest 10 ms: mean 59.5, median 10, p95 10, p99 1000
2 of 100 requests take 1000 ms, the rest 10 ms: mean 29.8, median 10, p95 10, p99 1000
1 of 100 requests take 1000 ms, the rest 10 ms: mean 19.9, median 10, p95 10, p99 10
```

## Listing 16.1 PerformanceLab.java (lines 12–18 of 111) — nearest-rank percentile

Book page 237. Status: excerpt; the same lines of `source/PerformanceLab.java`.

```java
static long percentile(long[] samples, double p) {
  if (samples.length == 0 || !(p > 0 && p <= 1))
    throw new IllegalArgumentException();
  long[] sorted = samples.clone();
  Arrays.sort(sorted);
  return sorted[(int)Math.ceil(p * sorted.length) - 1];
}
```

## ModelLab (book page 238)

```text
java -cp out ModelLab

$ java -cp out ModelLab
Amdahl's Law: speedup on N execution units
   serial part     N=2     N=4     N=8    N=64   limit
    20%           1.67    2.50    3.33    4.71     5.0
     5%           1.90    3.48    5.93   15.42    20.0

Little's Law: requests inside = rate x time inside
   200 requests/s x 50 ms = 10 requests inside on average
   200 requests/s x 200 ms = 40 requests inside on average

A 1 s stall, intended load one request every 10 ms for 2 s
   client waits for each reply:  101 samples, p50 1 ms, p90 1 ms, p99 1 ms
   measured from when each was due: 200 samples, p50 1 ms, p90 801 ms, p99 981 ms
```

## PerformanceLab, summarised (book page 240)

```text
java -cp out PerformanceLab | java -cp out Summarise

$ java -cp out PerformanceLab | java -cp out Summarise
java=21.0.13.1, processors=2, os=amd64
three trials each               lowest   median  highest
AtomicLong 1 threads   M ops/s     50.8    118.1    121.2
LongAdder  1 threads   M ops/s     64.5     66.6     70.1
AtomicLong 2 threads   M ops/s    123.6    130.1    130.7
LongAdder  2 threads   M ops/s     20.0     81.2     82.7
AtomicLong 4 threads   M ops/s    121.8    129.6    129.7
LongAdder  4 threads   M ops/s     82.3    116.5    129.3
AtomicLong 8 threads   M ops/s     86.4     86.5    129.3
LongAdder  8 threads   M ops/s    115.4    117.3    118.6
/health    1 workers   req/s     2387.5   3552.0   3667.1
                           p99 ms       7.1      7.2     16.5
/health    4 workers   req/s     7981.1   8789.0   8971.8
                           p99 ms       4.3      4.8      8.8
/health    8 workers   req/s     6881.4   7617.1   8289.3
                           p99 ms       5.0      5.1      7.8
```

## Finding where the time goes with JFR (suggested experiment; not executed) (book page 241)

```text
jcmd -l
jcmd PID JFR.start name=perf settings=profile duration=60s filename=perf.jfr
jfr summary perf.jfr
jfr print --events jdk.JavaMonitorEnter,jdk.ThreadPark perf.jfr
```
