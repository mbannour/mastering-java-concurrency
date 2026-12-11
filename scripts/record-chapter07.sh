#!/usr/bin/env bash
# Chapter 7: five programs, from interruption to DeadlineServer (v0.7) and two-phase shutdown.
source "$(dirname "$0")/lib.sh"
chapter_begin 07
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part2-helpers.sh"
build_out
TIMED="curl -sS -w '   (after %{time_total} s)\n'"

echo "-- Step 1: how do you ask a thread to stop?"
run_shell interrupt-lab "java -cp $OUT InterruptLab"
F="$TRANSCRIPTS/interrupt-lab.txt"
observe "$F" '^   InterruptedException; flag afterwards: false$' "throwing InterruptedException clears the flag"
observe "$F" '^sleeps, and returns when interrupted   : stopped$' "a sleeping task that returns on interruption stops"
observe "$F" '^sleeps in a loop, and swallows it      : STILL RUNNING 500 ms after interrupt\(\)$' "a task that swallows the exception keeps running"
observe "$F" '^sleeps in a loop, restores the flag    : stopped$' "restoring the flag and returning stops it"
observe "$F" '^computes, never checks                 : STILL RUNNING 500 ms after interrupt\(\)$' "a computation that never checks is unaffected"
observe "$F" '^computes, checks the flag as it goes   : stopped$' "a computation that checks isInterrupted() stops"

echo "-- Step 2: does a cancelled Future mean the work has stopped?"
run_shell future-lab "java -cp $OUT FutureLab"
F="$TRANSCRIPTS/future-lab.txt"
observe "$F" '^get\(200 ms\) timed out; the task is done: false$' "a timed get gives up while the task carries on"
observe "$F" '^   the Future is done: true; the task has finished cleaning up: false$' "the cancelled Future is done while the task is still cleaning up"
observe "$F" '^   half a second later, cleanup finished: true$' "cleanup is observed separately, later"

echo "-- Step 3: how long may a whole request take?"
run_shell budget-lab "java -cp $OUT BudgetLab"
F="$TRANSCRIPTS/budget-lab.txt"
observe "$F" '^a 200 ms timeout per stage: all three ran, (4[5-9][0-9]|5[0-4][0-9]) ms in total$' "timeouts per stage add up to about 450 ms"
observe "$F" '^one 300 ms deadline: stage 2 may use 1[0-4][0-9] ms$' "under one deadline, stage 2 gets only what stage 1 left"
observe "$F" '^one 300 ms deadline: stage 3 refused, no time left$' "and stage 3 is refused before it begins"

echo "-- Break it: a request that waited too long to be worth serving"
start_server deadline-60000-server RunDeadline 60000
silent deadline-silent
run_shell deadline-60000 "$TIMED http://127.0.0.1:$P/health"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/deadline-60000.txt" '^UP   \(after (1\.[5-9]|2\.[0-4])[0-9]* s\)$' "with a very large queue age limit, the queued health check is served about two seconds late"

start_server deadline-1000-server RunDeadline 1000
silent deadline-silent
run_shell deadline-1000 "$TIMED http://127.0.0.1:$P/health"
run_shell deadline-1000 "curl -sS -w '\n' http://127.0.0.1:$P/stats"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/deadline-silent.txt" "$TRANSCRIPTS"/deadline-*-server.txt
F="$TRANSCRIPTS/deadline-1000.txt"
observe "$F" '^curl: \((52|56)\) (Empty reply from server|Recv failure: Connection reset by peer)$' "with a one-second limit the stale connection is closed without being served"
observe "$F" '^   \(after (1\.[5-9]|2\.[0-4])[0-9]* s\)$' "at the moment the worker became free, about two seconds in, not at one second"
observe "$F" '^expired=1 rejected=0$' "the server counted one expiry"

echo "-- Step 4: how do you stop a server without dropping its work?"
run_shell drain-lab "java -cp $OUT DrainLab"
F="$TRANSCRIPTS/drain-lab.txt"
observe_count "$F" '^   shutdownGracefully returned true after 0\.[0-4] s$' 2 "a handler that finishes, and one that stops when interrupted: shutdown returns true at once"
observe "$F" '^   the client received: HTTP/1\.1 200 OK$' "and its client gets the 200"
observe_count "$F" '^   the client received: end of stream, no reply$' 2 "the interrupted and the deaf handler's clients get no reply"
observe "$F" '^   shutdownGracefully returned false after (0\.9|1\.[0-4]) s$' "a handler that ignores interruption: false after the one-second force period"

chapter_end
