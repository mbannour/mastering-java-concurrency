#!/usr/bin/env bash
# Chapter 12: three programs (StampedeLab, BlockedBinLab, FlightLab) and LoomServer v0.12.
source "$(dirname "$0")/lib.sh"
chapter_begin 12
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the three programs compile with -Xlint:all and no warnings"

echo "-- Fifty clients, one missing report"
run_lab stampede-lab StampedeLab
observe "$TRANSCRIPTS/stampede-lab.txt" '^get, load, put: +the report was produced 50 times for 50 clients \([0-9]+ ms\)$' \
  "get, load, put: every client produced the report"
observe "$TRANSCRIPTS/stampede-lab.txt" '^computeIfAbsent: +the report was produced +1 times for 50 clients \([0-9]+ ms\)$' \
  "computeIfAbsent produced it once"
observe "$TRANSCRIPTS/stampede-lab.txt" '^ReportCache: +the report was produced +1 times for 50 clients \([0-9]+ ms\)$' \
  "ReportCache produced it once"
observe "$TRANSCRIPTS/stampede-lab.txt" '^Stats\[entries=1, flights=0, hits=0, joins=49, loads=1, evictions=0\]$' \
  "one load, forty-nine joins"

echo "-- Step 2: why not computeIfAbsent?"
run_lab blocked-bin-lab BlockedBinLab
observe "$TRANSCRIPTS/blocked-bin-lab.txt" '^put of a different key in the same bin waited ([3-9][0-9]{2}|[0-9]{4,}) ms for the slow function of another key$' \
  "a put of another key in the same bin waits for the slow function (OpenJDK behaviour)"

echo "-- Step 4: the cases a cache gets wrong"
run_lab flight-lab FlightLab
observe "$TRANSCRIPTS/flight-lab.txt" '^t=99, +ttl 100: A1 \(still fresh\)$' "an entry is fresh while its age is less than the TTL"
observe "$TRANSCRIPTS/flight-lab.txt" '^t=100, ttl 100: A2 \(expired, loaded again\)$' "at exactly the TTL it is expired and loaded again"
observe "$TRANSCRIPTS/flight-lab.txt" '^capacity 2, after loading b and c: Stats\[entries=2, flights=0, hits=1, joins=0, loads=4, evictions=1\]$' \
  "capacity two: loading a third entry evicts one"
observe "$TRANSCRIPTS/flight-lab.txt" '^a is loaded again: A3 \(the oldest entry was evicted\)$' "the evicted entry was the oldest"
observe "$TRANSCRIPTS/flight-lab.txt" '^k invalidated while its load was running; the next get returns: new value$' \
  "a load invalidated while running is not stored"
observe "$TRANSCRIPTS/flight-lab.txt" '^a failed load reaches the caller: backend down$' "a failed load reaches the caller"
observe "$TRANSCRIPTS/flight-lab.txt" '^and is not cached; the next get returns: recovered$' "and is not remembered"

echo "-- The server"
start_loomserver v012-server
run_shell v012-requests "for i in 1 2 3 4 5; do curl -s http://127.0.0.1:$P/cached-report & done; wait; echo"
run_shell v012-requests "curl -s -w '\n' http://127.0.0.1:$P/cache-stats"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v012-requests.txt" '^(Report version 1){5}$' "five concurrent clients all receive the version-1 report"
observe "$TRANSCRIPTS/v012-requests.txt" '^Stats\[entries=1, flights=0, (hits=0, joins=4|hits=1, joins=3|hits=2, joins=2|hits=3, joins=1|hits=4, joins=0), loads=1, evictions=0\]$' \
  "five requests, one load; the rest are joins or hits"

chapter_end
