#!/usr/bin/env bash
# Chapter 17: LuckyTestLab, SleepTestLab and ConcurrencyTestingLab (source/).
# The stress line of LuckyTestLab varies by design and is checked for its form only.
# The JCStress sources in source/jcstress-lab/ need the JCStress harness and are not compiled or run here.
source "$(dirname "$0")/lib.sh"
chapter_begin 17
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the two programs compile with -Xlint:all and no warnings"

echo "-- Three tests of a registry with a check-then-act bug, twenty runs each"
run_lab lucky-test-lab LuckyTestLab
F="$TRANSCRIPTS/lucky-test-lab.txt"
observe "$F" '^sequential test:                     noticed the bug in 0 of 20 runs$' "the sequential test never sees the bug"
observe "$F" '^stress test, 4 threads x 50 opens:   noticed the bug in ([0-9]|1[0-9]|20) of 20 runs$' \
  "the stress test sees it in some number of runs, possibly none"
observe "$F" '^two threads held at a barrier:       noticed the bug in 20 of 20 runs$' "the forced interleaving sees it every time"

echo "-- Step 2: never wait with sleep"
run_lab sleep-test-lab SleepTestLab
F="$TRANSCRIPTS/sleep-test-lab.txt"
observe "$F" "^test that sleeps 50 ms, then checks:    FAILED: the second acquire was not refused$" \
  "the test that sleeps fails against a correct Semaphore"
observe "$F" "^test that waits for the worker's signal: passed$" "the test that waits for the worker's signal passes"

echo "-- Step 4: the laboratory, through the front door"
run_lab concurrency-testing-lab ConcurrencyTestingLab
F="$TRANSCRIPTS/concurrency-testing-lab.txt"
observe "$F" '^PASS controlled split update and atomic repair: false$' "platform threads: the barrier produces the lost update, then incrementAndGet repairs it"
observe "$F" '^PASS controlled split update and atomic repair: true$' "and the same on virtual threads"
observe_count "$F" '^PASS 100 phased rounds, 400 admissions, capacity and cleanup: (false|true), peak=[12]$' 2 \
  "a hundred phased rounds on each kind of thread, never more than two inside the gate (peak reported, not asserted)"
observe "$F" '^PASS real TCP injected failure, overload, permit and metrics recovery$' \
  "over real TCP: 503 while the permit is held, 500 from the injected failure, recovery, every counter audited"

chapter_end
