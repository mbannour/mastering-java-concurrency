#!/usr/bin/env bash
# Chapter 15: four programs (DeadlockLab, OrderLab, StarvedPoolLab, LivelockLab) and the ledger routes of v0.15.
source "$(dirname "$0")/lib.sh"
chapter_begin 15
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the four programs compile with -Xlint:all and no warnings"

echo "-- Two transfers in opposite directions"
run_lab deadlock-lab DeadlockLab
F="$TRANSCRIPTS/deadlock-lab.txt"
observe "$F" '^platform threads, one second later: A alive true, B alive true, balances 1000 / 1000$' \
  "platform threads: a second later both are alive, nothing threw, no money moved"
observe "$F" "^   the JVM's deadlock detector reports: transfer-A waits for a lock owned by transfer-B$" \
  "the detector names A waiting for B"
observe "$F" "^   the JVM's deadlock detector reports: transfer-B waits for a lock owned by transfer-A$" \
  "and B waiting for A"
# JDK 21 and JDK 25 both print "nothing" here: findDeadlockedThreads does not see virtual-thread cycles.
observe "$F" '^virtual threads, one second later: A alive true, B alive true, balances 1000 / 1000$' \
  "virtual threads: the same deadlock"
observe "$F" "^   the JVM's deadlock detector reports: nothing$" "and the same detector reports nothing"

echo "-- Step 1: one global lock order"
run_lab order-lab OrderLab
F="$TRANSCRIPTS/order-lab.txt"
observe "$F" '^both threads finished all 200000 attempts: true$' "with one lock order, all 200,000 opposite transfers finish"
observe "$F" '^   [0-9]+ moved a unit, the others found the source account empty; balances [0-9]+ \+ [0-9]+ = 2000$' \
  "the total is still 2,000 (the number moved varies)"

echo "-- Step 2: a deadlock with no locks"
run_lab starved-pool-lab StarvedPoolLab
F="$TRANSCRIPTS/starved-pool-lab.txt"
observe "$F" '^outer waited 500 ms for inner and gave up; inner had started: false; deadlock detector reports: nothing$' \
  "one worker waiting on its own queue: the inner task never starts and the detector reports nothing"
observe "$F" '^with a second worker: inner returned 42$' "a second worker removes the cycle"

echo "-- Step 3: busy, and going nowhere"
run_lab livelock-lab LivelockLab
F="$TRANSCRIPTS/livelock-lab.txt"
observe "$F" '^opposite order, retry in step: 2000 attempts, 0 completed, nobody ever blocked$' \
  "livelock: 2,000 attempts, none completed, nobody blocked"
observe "$F" '^same order, retry in step:     2000 attempts, 1000 completed, nobody ever blocked$' \
  "the same polite code with one lock order completes every round"

echo "-- The server"
start_loomserver v015-server
run_shell ledger "curl -s -w '\n' -X POST http://127.0.0.1:$P/ledger/forward"
run_shell ledger "curl -s -w '\n' -X POST http://127.0.0.1:$P/ledger/reverse"
run_shell ledger "curl -s -w '\n' -X POST http://127.0.0.1:$P/ledger/forward"
run_shell ledger "curl -s -w '\n' http://127.0.0.1:$P/ledger"
stop_bg "$SERVER"
observe_count "$TRANSCRIPTS/ledger.txt" '^Transferred$' 3 "POST /ledger/forward, /reverse, /forward: three transfers"
observe "$TRANSCRIPTS/ledger.txt" '^Snapshot\[first=999, second=1001\]$' "GET /ledger: Snapshot[first=999, second=1001]"

chapter_end
