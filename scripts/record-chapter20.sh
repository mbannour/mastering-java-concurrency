#!/usr/bin/env bash
# Chapter 20: three programs, from a loop that runs a slow handler inline to ReactorServer v0.20.
source "$(dirname "$0")/lib.sh"
chapter_begin 20
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"

cmp -s chapter20/src/ReactorServer.java source/ReactorServer.java || { echo "chapter20/src/ReactorServer.java differs from source/" >&2; exit 1; }
compile_part5_steps

# work_then_health NAME: one client asks for /work; 0.2 s later another asks for /health.
work_then_health() {
  run_shell "$1" "{ curl -s -o /dev/null -w 'work:   %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/work & sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/health; wait; } | $ROUND_TIMES"
}

echo "-- Step 1: a slow handler called on the event loop"
P=$(free_port)
start_bg inline-server java -cp "$CP" Step1Inline "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/inline-server.txt" 'listening on port'
work_then_health inline
stop_bg "$SERVER"
observe "$TRANSCRIPTS/inline.txt" '^work:   200 after (0\.9|1\.[0-4]) s$' "/work takes its second"
observe "$TRANSCRIPTS/inline.txt" '^health: 200 after (0\.[5-9]|1\.[0-2]) s$' "the health check waits for the other client's work to finish"

echo "-- Version 0.20: work offloaded to a bounded pool"
P=$(free_port)
start_bg reactor-server java -cp "$CP" RunReactor "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/reactor-server.txt" '^Reactor loopback port'
work_then_health reactor
observe "$TRANSCRIPTS/reactor.txt" '^work:   200 after (0\.9|1\.[0-4]) s$' "the work still takes its second"
observe "$TRANSCRIPTS/reactor.txt" '^health: 200 after 0\.[0-2] s$' "the health check no longer waits for it"

echo "-- Step 3: backpressure, eight requests for six reservations"
run_shell reactor-eight "for i in 1 2 3 4 5 6 7 8; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:$P/work & done; wait"
stop_bg "$SERVER"
{ grep -E '^[0-9]{3} after' "$TRANSCRIPTS/reactor-eight.txt" | eval "$ROUND_TIMES" | sort -k3,3n
  grep -E '^[0-9]{3} after' "$TRANSCRIPTS/reactor-eight.txt" | awk '$1==503{r++} $1==200{s++} END{printf "(refused: %d, served: %d)\n", r, s}'
} >"$TRANSCRIPTS/reactor-eight-sorted.txt"
cat "$TRANSCRIPTS/reactor-eight-sorted.txt"
observe_count "$TRANSCRIPTS/reactor-eight-sorted.txt" '^503 after 0\.[0-2] s$' 2 "two requests are refused within milliseconds with 503"
observe_count "$TRANSCRIPTS/reactor-eight-sorted.txt" '^200 after (0\.9|1\.[0-4]) s$' 2 "two admitted requests finish after about one second"
observe_count "$TRANSCRIPTS/reactor-eight-sorted.txt" '^200 after (1\.9|2\.[0-4]) s$' 2 "two after about two seconds"
observe_count "$TRANSCRIPTS/reactor-eight-sorted.txt" '^200 after (2\.9|3\.[0-4]) s$' 2 "and two after about three: six admitted, two at a time"
observe "$TRANSCRIPTS/reactor-eight-sorted.txt" '^\(refused: 2, served: 6\)$' "refused: 2, served: 6"

echo "-- Step 4: the reply nobody is waiting for"
run_shell stalelab "java -cp $CP StaleLab"
observe "$TRANSCRIPTS/stalelab.txt" '^client: connection closed with no reply after 0\.[5-6] s$' "the client is disconnected at its half-second budget, with no reply"
observe "$TRANSCRIPTS/stalelab.txt" '^at that moment:  stale completions 0, reservations available 5 of 6$' "at that moment the reservation is still taken"
observe "$TRANSCRIPTS/stalelab.txt" '^one second on:   stale completions 1, reservations available 6 of 6$' "a second later one stale completion is counted and all six reservations are free"

chapter_end
