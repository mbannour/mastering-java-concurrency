#!/usr/bin/env bash
# Chapter 18: Step1Blind, Step2Observable, HistogramLab and JfrLab, over DispatchTelemetry (source/).
# Both servers receive the chapter's traffic: five fast requests, then two that take 1.2 s and one that hits
# a bug, concurrently. In the server transcript the timestamps are replaced by "..."; the heap and thread
# lines of /telemetry are checked in the raw reply and left out of the transcript, as in the book.
# JfrLab writes dispatch.jfr to a temporary directory and deletes it.
source "$(dirname "$0")/lib.sh"
chapter_begin 18
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the four programs compile with -Xlint:all and no warnings"

# traffic NAME: the chapter's eight requests; the client side (status, time) is appended to NAME.txt.
traffic() {
  local name="$1" i pids=()
  for i in 1 2 3 4 5; do
    run_shell "$name" "curl -s -o /dev/null -w '%{http_code} /fast\n' http://127.0.0.1:$P/fast"
  done
  echo "\$ (two slow requests and a buggy one, concurrently)" | tee -a "$TRANSCRIPTS/$name.txt"
  curl -s -o /dev/null -w '%{http_code} /slow after %{time_total} s\n' "http://127.0.0.1:$P/slow" >"$BUILD/slow1" & pids+=($!)
  sleep 0.1
  curl -s -o /dev/null -w '%{http_code} /buggy\n' "http://127.0.0.1:$P/buggy" >"$BUILD/buggy" & pids+=($!)
  curl -s -o /dev/null -w '%{http_code} /slow after %{time_total} s\n' "http://127.0.0.1:$P/slow" >"$BUILD/slow2" & pids+=($!)
  wait "${pids[@]}"
  cat "$BUILD/slow1" "$BUILD/buggy" "$BUILD/slow2" | tee -a "$TRANSCRIPTS/$name.txt"
}

echo "-- A server with only a health check"
start_server_class() {
  local name="$1" class="$2"
  P=$(free_port)
  start_bg "$name" java -cp "$OUT" "$class" "$P"
  SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$name.txt" 'listening on port'
}
start_server_class step1-server Step1Blind
traffic step1-blind
run_shell step1-blind "curl -s -w '\n' http://127.0.0.1:$P/health"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step1-blind.txt" '^500 /buggy$' "the traffic included a failed request (and two of 1.2 s)"
observe "$TRANSCRIPTS/step1-blind.txt" '^UP$' "afterwards /health says UP"
observe_count "$TRANSCRIPTS/step1-server.txt" '.' 1 "and the server printed nothing but its listening line"

echo "-- Step 1: the same traffic, instrumented"
start_server_class step2-server Step2Observable
traffic step2-observable
run_shell step2-observable "curl -s http://127.0.0.1:$P/telemetry | grep -v -e '^heap_used=' -e '^platform_threads='"
curl -s "http://127.0.0.1:$P/telemetry" >"$BUILD/telemetry-raw.txt"
run_shell step2-observable "curl -s -w '\n' http://127.0.0.1:$P/ready"
stop_bg "$SERVER"
sed -i -E 's/"time":"[^"]*"/"time":"..."/' "$TRANSCRIPTS/step2-server.txt"
F="$TRANSCRIPTS/step2-server.txt"
cat "$F"
observe_count "$F" '^\{"event":"dispatch","time":"...","request_id":[1-8],"status":[0-9]{3},"duration_ns":[0-9]+\}$' 8 \
  "eight JSON log lines, one per dispatch, each with a server-generated request id"
observe_count "$F" '"status":500,' 1 "exactly one dispatch recorded status 500"
observe_count "$F" '"status":200,"duration_ns":(1[2-9][0-9]{8}|[2-9][0-9]{9})\}$' 2 "two dispatches took 1.2 seconds or more"
F="$TRANSCRIPTS/step2-observable.txt"
observe "$F" '^completed=8$' "/telemetry: completed=8"
observe "$F" '^failed=1$' "/telemetry: failed=1"
observe "$F" '^buckets=\[[0-9]+, [0-9]+, [0-9]+, [0-9]+, [0-9]+, 2\]$' "six buckets; the two 1.2 s requests are in the last"
observe "$BUILD/telemetry-raw.txt" '^heap_used=[0-9]+$' "/telemetry also reports heap in use"
observe "$BUILD/telemetry-raw.txt" '^platform_threads=[0-9]+$' "and the number of platform threads"
observe "$F" '^READY$' "/ready: READY"

echo "-- Step 2: why not keep every latency?"
run_lab histogram-lab HistogramLab
F="$TRANSCRIPTS/histogram-lab.txt"
observe "$F" '^keeping every latency: 2000 requests/s for a day = 172,800,000 samples = 1,382 MB as a long\[\]$' \
  "a day of samples at 2,000 requests/s is 1,382 MB"
observe "$F" '^keeping six counters:  48 bytes, on any day$' "six counters are 48 bytes"
observe "$F" '^10 ms exactly, and 10 ms \+ 1 ns: \[1, 1, 0, 0, 0, 0\]$' "exactly 10 ms is in the first bucket, one nanosecond more in the second"
observe "$F" '^95 x 4 ms, 3 x 180 ms, 2 x 420 ms \(failed\): \[95, 0, 0, 5, 0, 0\] completed=100 failed=2$' "a hundred requests in six counters"
observe "$F" '^the 99th percentile is somewhere in the bucket 100-500 ms \(the true value was 420 ms\)$' \
  "the histogram can only place p99 between 100 and 500 ms"

echo "-- Step 4: the JVM's own recorder"
run_lab jfr-lab JfrLab
F="$TRANSCRIPTS/jfr-lab.txt"
observe "$F" '^recording written: dispatch\.jfr, [0-9]+ KB$' "a real recording is written to disk"
observe_count "$F" '^  loomserver\.Dispatch  requestId=[1-4]  status=(200|404|503|500)  thread=main$' 4 \
  "and read back: four loomserver.Dispatch events, status 200, 404, 503 and 500"
observe "$F" '^log lines written: 4; histogram completed=4 failed=2$' "four log lines; the histogram counts two failures"

chapter_end
