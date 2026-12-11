#!/usr/bin/env bash
# Chapter 13: three programs (WaitingLab, ConditionLab, ReadWriteLab) and LoomServer v0.13.
source "$(dirname "$0")/lib.sh"
chapter_begin 13
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the three programs compile with -Xlint:all and no warnings"

echo "-- A monitor waits for as long as it takes"
run_lab waiting-lab WaitingLab
observe "$TRANSCRIPTS/waiting-lab.txt" '^synchronized, interrupted at 0\.2 s: +got the monitor after (0\.9|1\.[0-2]) s$' \
  "a thread interrupted while entering synchronized keeps waiting until it gets the monitor"
observe "$TRANSCRIPTS/waiting-lab.txt" '^lock\.tryLock\(\): +gave up, lock busy after 0\.[01] s$' "tryLock() refuses at once"
observe "$TRANSCRIPTS/waiting-lab.txt" '^lock\.tryLock\(300 ms\): +gave up, timed out after 0\.[34] s$' "tryLock(300 ms) gives up at the limit"
observe "$TRANSCRIPTS/waiting-lab.txt" '^lock\.lockInterruptibly\(\), interrupted at 0\.2 s: +gave up, interrupted after 0\.[23] s$' \
  "lockInterruptibly() gives up when interrupted"

echo "-- Step 2: waiting for a condition, not for a lock"
run_lab condition-lab ConditionLab
observe "$TRANSCRIPTS/condition-lab.txt" '^if \(full\) await\(\): +one slot released to two waiters: used = 2 of 1$' \
  "with if, two woken waiters both take the one slot"
observe "$TRANSCRIPTS/condition-lab.txt" '^while \(full\) await\(\): one slot released to two waiters: used = 1 of 1, one waiter still waiting$' \
  "with while, the second waiter re-tests and waits again"

echo "-- Step 4: when most callers only read"
run_lab read-write-lab ReadWriteLab
observe "$TRANSCRIPTS/read-write-lab.txt" '^I hold the read lock\. +Another thread can read: +true$' "readers share the read lock"
observe "$TRANSCRIPTS/read-write-lab.txt" '^ +I can upgrade to write: +false$' "a reader cannot upgrade"
observe "$TRANSCRIPTS/read-write-lab.txt" '^I hold the write lock\. +Another thread can read: +false$' "a writer excludes readers"
observe "$TRANSCRIPTS/read-write-lab.txt" '^ +I can downgrade to read: +true$' "a writer can downgrade"
observe "$TRANSCRIPTS/read-write-lab.txt" '^After downgrading\. +Another thread can read: +true$' "after downgrading other readers may enter"
observe "$TRANSCRIPTS/read-write-lab.txt" '^Optimistic read, nobody wrote: +still valid: true$' "an undisturbed optimistic stamp validates"
observe "$TRANSCRIPTS/read-write-lab.txt" '^Optimistic read, a write in between: +still valid: false$' "a write in between invalidates the stamp"

echo "-- The server"
start_loomserver v013-server
run_shell v013-warmup "curl -s -w '\n' http://127.0.0.1:$P/slot-work"
run_shell v013-requests "for i in 1 2 3; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:$P/slot-work & done; wait"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v013-warmup.txt" '^Slot processed$' "/slot-work takes a slot and does its work"
observe_count "$TRANSCRIPTS/v013-requests.txt" '^200 after [0-9.]+ s$' 3 "three simultaneous requests to /slot-work, two slots: all three are served"
observe "$TRANSCRIPTS/v013-requests.txt" '^200 after 0\.(1[5-9]|[2-9])[0-9]* s$' "the third waited for a slot within its budget instead of being refused"

chapter_end
