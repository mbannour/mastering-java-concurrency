#!/usr/bin/env bash
# Chapter 14: four programs (AbaLab, SpinLab, ParkLab, GateLab) and LoomServer v0.14.
source "$(dirname "$0")/lib.sh"
chapter_begin 14
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the four programs compile with -Xlint:all and no warnings"

echo "-- Step 1: what does a successful compare-and-set prove?"
run_lab aba-lab AbaLab
observe "$TRANSCRIPTS/aba-lab.txt" '^AtomicReference: +compareAndSet\(A, C\) after A -> B -> A: true$' "a plain reference CAS succeeds after A -> B -> A"
observe "$TRANSCRIPTS/aba-lab.txt" '^AtomicStampedReference: compareAndSet\(A, C, stamp 0\) when the stamp is 2: false$' "the stamped CAS detects the intervening change"
observe "$TRANSCRIPTS/aba-lab.txt" '^two threads read 10: CAS\(10, 11\) -> true, CAS\(10, 12\) -> false, value 11$' "of two threads racing from 10, exactly one wins"

echo "-- Step 2: is compare-and-set enough to build a lock?"
run_lab spin-lab SpinLab
observe "$TRANSCRIPTS/spin-lab.txt" '^SpinLock: +while waiting 500 ms the waiter was RUNNABLE, made [0-9]+ million attempts and used ([2-9][0-9]{2}|[0-9]{4,}) ms of CPU$' \
  "the spinning waiter is RUNNABLE and burns processor time for the wait"
observe "$TRANSCRIPTS/spin-lab.txt" '^AdmissionGate: while waiting 500 ms the waiter was TIMED_WAITING and used [0-4]?[0-9] ms of CPU$' \
  "the AdmissionGate waiter is parked and uses next to no processor time"

echo "-- Step 3: how does a thread stop running?"
run_lab park-lab ParkLab
observe "$TRANSCRIPTS/park-lab.txt" '^park with no permit: +returned after about (1[5-9]0|2[0-9]0|300) ms$' "park with no permit waits (here, up to its 200 ms cap)"
observe "$TRANSCRIPTS/park-lab.txt" '^unpark first, then park: +returned after about (0|10|20) ms$' "an early unpark is not lost"
observe "$TRANSCRIPTS/park-lab.txt" '^unpark twice, then park twice: the second returned after about (1[5-9]0|2[0-9]0|300) ms$' "permits do not add up"
observe "$TRANSCRIPTS/park-lab.txt" '^interrupted, then park: +returned after about (0|10|20) ms, no exception, interrupt flag still true$' \
  "interruption makes park return without an exception and without clearing the flag"

echo "-- Step 4: state, a queue, and parking"
run_lab gate-lab GateLab
observe "$TRANSCRIPTS/gate-lab.txt" '^first acquire: +true, second: true, available 0$' "two places, both taken"
observe "$TRANSCRIPTS/gate-lab.txt" '^third, with 100 ms to wait: false after about (90|1[0-4]0) ms$' "a third caller is refused at its deadline"
observe "$TRANSCRIPTS/gate-lab.txt" '^after one release, third: true$' "a release lets it in"
observe "$TRANSCRIPTS/gate-lab.txt" '^a release too many: IllegalStateException: over-release$' "over-release is detected"
observe "$TRANSCRIPTS/gate-lab.txt" '^8 threads x 10000 passes: most inside at once [12], available afterwards 2$' \
  "under eight virtual threads never more than two are inside, and both places are free at the end"

echo "-- The server"
start_loomserver v014-server
run_shell v014-warmup "curl -s -w '\n' http://127.0.0.1:$P/gate-work"
run_shell v014-requests "for i in 1 2 3; do curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' http://127.0.0.1:$P/gate-work & done; wait"
run_shell v014-requests "curl -s -w '\n' http://127.0.0.1:$P/gate-stats"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v014-warmup.txt" '^Gate processed$' "/gate-work passes the gate and does its work"
observe_count "$TRANSCRIPTS/v014-requests.txt" '^200 after [0-9.]+ s$' 3 "three simultaneous requests to /gate-work, two places: all three are served"
observe "$TRANSCRIPTS/v014-requests.txt" '^200 after 0\.(1[5-9]|[2-9])[0-9]* s$' "the third was parked until a place was free"
observe "$TRANSCRIPTS/v014-requests.txt" '^available=2$' "/gate-stats: both places are free afterwards"

chapter_end
