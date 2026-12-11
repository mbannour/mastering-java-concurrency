#!/usr/bin/env bash
# Chapter 9: four programs, from overlapped Futures to AsyncWork and the /dashboard of v0.9.
# The Java 25 ComposeLab line needs JAVA25_HOME (or `java` itself being Java 25).
# The dashboard is served by LoomServer's main, as in the book (Appendix G).
source "$(dirname "$0")/lib.sh"
chapter_begin 09
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part2-helpers.sh"
build_out
FEATURE=$(java_feature)

echo "-- Two independent calls"
run_shell overlap-lab "java -cp $OUT OverlapLab"
F="$TRANSCRIPTS/overlap-lab.txt"
observe "$F" '^one after the other: profile \+ activity after (79[0-9]|8[0-9][0-9]|9[0-9][0-9]) ms$' "in sequence, the sum of 300 and 500 ms"
observe "$F" '^two Futures:         profile \+ activity after (49[0-9]|5[0-9][0-9]|6[0-4][0-9]) ms$' "overlapped, about the longer of the two"
observe "$F" '^activity failed after 50 ms; get\(\) in order reported it after (49[0-9]|5[0-9][0-9]|6[0-4][0-9]) ms$' "a failure after 50 ms is reported only after the slow call, in source order"

echo "-- Step 1: can the result itself say what happens next?"
run_shell compose-lab "java -cp $OUT ComposeLab"
F="$TRANSCRIPTS/compose-lab.txt"
observe "$F" '^a = 3:  thenApply -> 4, thenCompose -> 6, thenCombine done: false, allOf done: false$' "a = 3: map and flatten complete; combine and allOf wait for b"
observe "$F" '^b = 5:  thenCombine -> 8, allOf done: true$' "b = 5: both complete"
observe "$F" '^thenApply ran on:            main$' "a non-async callback runs on the thread that completed the future"
observe "$F" '^thenApplyAsync ran on:       (a common-pool worker|a new thread \(the common pool is too small here\))$' "the Async variant runs on the default executor, which depends on processors and release"
observe "$F" '^thenApplyAsync\(f, mine\) on:  my-executor$' "or on the executor supplied"
observe "$F" '^a fails: thenApply failed too: true, thenCombine done: false, sibling cancelled: false, exceptionally -> -1$' "a failure passes through thenApply; thenCombine waits; nothing cancels the sibling; exceptionally recovers"

run_shell compose-lab-2cpu "java -XX:ActiveProcessorCount=2 -cp $OUT ComposeLab | grep thenApplyAsync"
if [[ "$FEATURE" == 21 ]]; then
  observe "$TRANSCRIPTS/compose-lab-2cpu.txt" '^thenApplyAsync ran on:       a new thread \(the common pool is too small here\)$' "Java 21 on two processors: common-pool parallelism 1, so a new thread per task"
else
  observe "$TRANSCRIPTS/compose-lab-2cpu.txt" '^thenApplyAsync ran on:       a common-pool worker$' "Java $FEATURE on two processors: the default is always the common pool"
fi

J25="${JAVA25_HOME:-}"
if [[ -z "$J25" && "$FEATURE" == 25 ]]; then J25="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"; fi
if [[ -n "$J25" ]]; then
  run_shell compose-lab-java25 "JAVA25_HOME=$J25; \$JAVA25_HOME/bin/java -XX:ActiveProcessorCount=2 -cp $OUT ComposeLab | grep thenApplyAsync"
  observe "$TRANSCRIPTS/compose-lab-java25.txt" '^thenApplyAsync ran on:       a common-pool worker$' "the same class file on Java 25, two processors: a common-pool worker"
else
  echo "JAVA25_HOME is not set: the Java 25 ComposeLab line is not recorded"
fi

echo "-- Step 2: what does a timeout do to the work?"
run_shell timeout-lab "java -cp $OUT TimeoutLab"
F="$TRANSCRIPTS/timeout-lab.txt"
observe "$F" '^orTimeout\(100 ms\): the future ended with TimeoutException; the work had ended: false$' "orTimeout ends the future while the work is still running"
observe "$F" '^cancel\(true\):      the future ended with CancellationException; the work had ended: false$' "cancel(true) ends the future while the work is still running"
observe_count "$F" '^     the work ran to its end; it was interrupted: false$' 2 "both times the work ran to its end, uninterrupted"

echo "-- Step 3: when may the permit be returned?"
run_shell permit-lab "java -cp $OUT PermitLab"
F="$TRANSCRIPTS/permit-lab.txt"
observe "$F" '^  cancelled while the work is running; permits available: 1$' "a permit tied to the future comes back while the work still runs"
observe "$F" '^  cancelled while the work is running; permits available: 0$' "AsyncWork keeps it while the work runs"
observe "$F" '^  after the work has ended; permits available: 1$' "and returns it when the work has ended"

echo "-- Step 4: the dashboard"
start_server dashboard-server LoomServer
# One unrecorded request first, so that the recorded time measures the overlap, not class loading.
curl -s -o /dev/null "http://127.0.0.1:$P/dashboard" || true
run_shell dashboard "curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/dashboard"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/dashboard.txt" '^profile / activity   \(after 0\.(1[5-9]|2[0-4])[0-9]* s\)$' "the dashboard combines both calls in about the longer one, not the 250 ms sum"

chapter_end
