#!/usr/bin/env bash
# Chapter 8: four programs, from a starved worker pool to Bulkhead and TokenBucket (v0.8).
source "$(dirname "$0")/lib.sh"
chapter_begin 08
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part2-helpers.sh"
build_out

# Three reports together and a health check 200 ms later; the scheduler decides the order of the
# report lines, so the output is sorted.
four_requests() {
  run_shell "$1" "{ for i in 1 2 3; do curl -s -o /dev/null -w 'report: %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/report & done; sleep 0.2; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/health; wait; } | sort"
}

echo "-- One slow route takes every worker"
start_server starved-server Step1Starved
four_requests starved
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/starved-server.txt"
F="$TRANSCRIPTS/starved.txt"
observe "$F" '^health: 200 after (0\.[89]|1\.[0-4])[0-9]* s$' "the health check, which needs no dependency, waits about 1.3 s for a worker"
observe_count "$F" '^report: 200 after (1\.[4-9]|2\.[0-4])[0-9]* s$' 3 "all three workers went to the slow route"

echo "-- Step 1: how do you limit the use of one thing?"
run_shell semaphore-lab "java -cp $OUT SemaphoreLab"
F="$TRANSCRIPTS/semaphore-lab.txt"
observe "$F" '^release on the next line: 0 of 10 permits left after 200 calls, 100 calls refused$' "releasing on the next line leaks a permit per failure"
observe "$F" '^release in finally:       10 of 10 permits left after 200 calls, 0 calls refused$' "releasing in finally keeps all ten"
observe "$F" '^release\(\) with nothing acquired: 3 permits in a semaphore created with 2$' "an extra release quietly adds capacity"

echo "-- Step 2: what should happen to the caller who cannot get a permit?"
start_server bulkhead-server Step2Bulkhead
four_requests bulkhead
F="$TRANSCRIPTS/bulkhead.txt"
observe "$F" '^health: 200 after 0\.[0-2][0-9]* s$' "the health check is answered immediately"
observe_count "$F" '^report: 200 after (1\.[4-9]|2\.[0-4])[0-9]* s$' 2 "two reports hold the two permits"
observe "$F" '^report: 503 after 0\.[0-2][0-9]* s$' "the third report is told 503 in milliseconds"

echo "-- Step 3: how do you limit how often, not how many?"
run_shell bucket-lab "java -cp $OUT BucketLab"
F="$TRANSCRIPTS/bucket-lab.txt"
observe "$F" '^at 0 ms, five requests:      pass pass pass refuse refuse$' "a burst of three passes, two are refused"
observe "$F" '^250 ms later, one request:   refuse$' "half a token is not a token"
observe "$F" '^500 ms later, two requests:  pass refuse$' "after half a second one token has accumulated"
observe "$F" '^a minute later, five requests: pass pass pass refuse refuse$' "after a minute the bucket holds three, not 120"

run_shell limited "for i in 1 2 3 4 5; do curl -s -o /dev/null -w '%{http_code} ' http://127.0.0.1:$P/limited; done; echo"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/bulkhead-server.txt"
observe "$TRANSCRIPTS/limited.txt" '^200 200 200 429 429 $' "on the server, five quick requests: 200 200 200 429 429"

chapter_end
