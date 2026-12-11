#!/usr/bin/env bash
# Chapter 16: MeasureLab, ModelLab, and PerformanceLab (source/) summarised by Summarise.
# ModelLab and MeasureLab's percentile lines are exact; every timing is checked for its shape only.
# PerformanceLab's raw CSV is kept beside the transcript as steps/transcripts/performance-lab.csv.
source "$(dirname "$0")/lib.sh"
chapter_begin 16
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the three programs compile with -Xlint:all and no warnings"

echo "-- One method call, cold and warm; a hundred request times four ways"
run_lab measure-lab MeasureLab
F="$TRANSCRIPTS/measure-lab.txt"
observe "$F" '^the first call took [0-9]+\.[0-9] microseconds$' "the first call is timed in microseconds"
observe "$F" '^the first call was slower by a factor of ([2-9]|[1-9][0-9]+) \(checksum true\)$' \
  "the same call is several times slower cold than warm, and its result is checked"
observe "$F" '^5 of 100 requests take 1000 ms, the rest 10 ms: mean 59\.5, median 10, p95 10, p99 1000$' \
  "five slow in a hundred: mean 59.5, a time no request took; median and p95 say 10"
observe "$F" '^2 of 100 requests take 1000 ms, the rest 10 ms: mean 29\.8, median 10, p95 10, p99 1000$' \
  "two slow: only p99 shows them"
observe "$F" '^1 of 100 requests take 1000 ms, the rest 10 ms: mean 19\.9, median 10, p95 10, p99 10$' \
  "one slow: p99 stops showing it"

echo "-- Step 2: three models"
run_lab model-lab ModelLab
F="$TRANSCRIPTS/model-lab.txt"
observe "$F" '^    20%           1\.67    2\.50    3\.33    4\.71     5\.0$' "Amdahl, 20% serial: 3.33 on eight units, 4.71 on 64, ceiling 5"
observe "$F" '^     5%           1\.90    3\.48    5\.93   15\.42    20\.0$' "Amdahl, 5% serial: 5.93 on eight units, ceiling 20"
observe "$F" '^   200 requests/s x 200 ms = 40 requests inside on average$' "Little: four times as long, four times as many inside"
observe "$F" '^   client waits for each reply:  101 samples, p50 1 ms, p90 1 ms, p99 1 ms$' \
  "the closed-loop client records 101 samples and a 1 ms p99"
observe "$F" '^   measured from when each was due: 200 samples, p50 1 ms, p90 801 ms, p99 981 ms$' \
  "measured from the intended send time: 200 samples, p90 801 ms"

echo "-- Step 3: the counters and the server"
{
  echo "\$ java -cp out PerformanceLab | java -cp out Summarise"
  java -cp "$OUT" PerformanceLab | tee "$TRANSCRIPTS/performance-lab.csv" | java -cp "$OUT" Summarise 2>&1
} | tee "$TRANSCRIPTS/performance.txt"
F="$TRANSCRIPTS/performance.txt"
observe "$F" '^java=[0-9][0-9.+a-zA-Z-]*, processors=[0-9]+, os=' "the header states the JVM, processor count and architecture"
observe_count "$F" '^(AtomicLong|LongAdder ) [1248] threads   M ops/s +[0-9.]+ +[0-9.]+ +[0-9.]+$' 8 \
  "both counters at 1, 2, 4 and 8 threads, three trials each (every total checked by the lab)"
observe_count "$F" '^/health    [148] workers   req/s +[0-9.]+ +[0-9.]+ +[0-9.]+$' 3 \
  "/health on 1, 4 and 8 workers, 400 checked replies per trial, as lowest, median and highest"

chapter_end
