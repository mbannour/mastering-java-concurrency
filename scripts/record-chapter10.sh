#!/usr/bin/env bash
# Chapter 10: four programs (VisibilityLab, InvariantLab, CheckThenActLab, CasLab) and LoomServer v0.10.
source "$(dirname "$0")/lib.sh"
chapter_begin 10
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the four programs compile with -Xlint:all and no warnings"

echo "-- A program that should stop and does not"
run_lab visibility-lab VisibilityLab
observe "$TRANSCRIPTS/visibility-lab.txt" '^plain field: +main wrote stop = true; (three seconds later the worker is STILL SPINNING|the worker stopped within [0-9]+ ms)$' \
  "the plain-field run reports its outcome (staying in the loop is permitted, not required)"
observe "$TRANSCRIPTS/visibility-lab.txt" '^volatile field: main wrote stop = true; the worker stopped within [0-9]+ ms$' \
  "with a volatile field the worker sees the write and stops"

echo "-- Step 2: one field, or a rule between fields?"
run_lab invariant-lab InvariantLab
observe "$TRANSCRIPTS/invariant-lab.txt" '^three AtomicLongs: +[1-9][0-9]* of 1000000 snapshots broke started = active \+ completed$' \
  "three AtomicLongs: some snapshots break started = active + completed"
observe "$TRANSCRIPTS/invariant-lab.txt" '^afterwards, at rest: +started=([0-9]+) active=0 completed=\1 \(consistent: true\)$' \
  "at rest the three counters agree exactly: no update was lost"
observe "$TRANSCRIPTS/invariant-lab.txt" '^one monitor \(RequestMetrics\): 0 of 1000000 snapshots broke it$' \
  "with one monitor no snapshot breaks the rule"

echo "-- Step 3: is a thread-safe collection enough?"
run_lab check-then-act-lab CheckThenActLab
observe "$TRANSCRIPTS/check-then-act-lab.txt" '^concurrent set, capacity 1, check then add: size 2$' \
  "check-then-act on a concurrent set registers two sessions with capacity one"
observe "$TRANSCRIPTS/check-then-act-lab.txt" '^SessionRegistry, capacity 1: size 1, outcomes \[CREATED, FULL\]$' \
  "SessionRegistry decides under one monitor: one created, one full"

echo "-- Step 4: can it be done without a lock?"
run_lab cas-lab CasLab
observe "$TRANSCRIPTS/cas-lab.txt" '^get\(\) then incrementAndGet\(\), 200 runs: highest count (50[1-9]|5[1-9][0-9]|[6-9][0-9][0-9]|[0-9]{4,}) \(limit 500\)$' \
  "get() then incrementAndGet() passes the limit in at least one run"
observe "$TRANSCRIPTS/cas-lab.txt" '^compareAndSet loop, 200 runs: +highest count 500 \(limit 500\)$' \
  "the compare-and-set loop never passes the limit"

echo "-- The server"
start_loomserver v010-server
run_shell v010-requests "curl -s -w '\n' http://127.0.0.1:$P/health"
run_shell v010-requests "curl -s http://127.0.0.1:$P/nothing-here -o /dev/null -w '%{http_code}\n'"
run_shell v010-requests "curl -s http://127.0.0.1:$P/metrics"
run_shell v010-requests "curl -s -w '\n' -X POST -H 'X-Session-Key: alice' http://127.0.0.1:$P/session/open"
run_shell v010-requests "curl -s -w '\n' -X POST -H 'X-Session-Key: alice' http://127.0.0.1:$P/session/open"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v010-requests.txt" '^UP$' "/health is served"
observe "$TRANSCRIPTS/v010-requests.txt" '^404$' "an unknown path is a 404"
observe "$TRANSCRIPTS/v010-requests.txt" '^started=3$' "/metrics: three dispatches started, the metrics request included"
observe "$TRANSCRIPTS/v010-requests.txt" '^active=1$' "/metrics: the metrics request itself is the one still active"
observe "$TRANSCRIPTS/v010-requests.txt" '^completed=2$' "/metrics: the health check and the 404 completed"
observe "$TRANSCRIPTS/v010-requests.txt" '^failed=0$' "/metrics: a 404 is not a failure"
observe "$TRANSCRIPTS/v010-requests.txt" '^Created$' "the first open of a session key creates it"
observe "$TRANSCRIPTS/v010-requests.txt" '^Already registered$' "opening it again is idempotent"

chapter_end
