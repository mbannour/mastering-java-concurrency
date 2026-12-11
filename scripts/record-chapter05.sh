#!/usr/bin/env bash
# Chapter 5: five programs, from the sequential v0.4 server to ConcurrentServer (v0.5).
source "$(dirname "$0")/lib.sh"
chapter_begin 05
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part2-helpers.sh"
build_out
TIMED="curl -sS -w '   (after %{time_total} s)\n'"

echo "-- The confession: one silent client and a sequential server"
start_server step1-server Step1Sequential
silent step1-silent
run_shell step1-health "$TIMED http://127.0.0.1:$P/health"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/step1-silent.txt"
observe "$TRANSCRIPTS/step1-health.txt" '^UP   \(after (1\.[5-9]|2\.[0-4])[0-9]* s\)$' "v0.4: a silent client makes the health check wait about two seconds"

echo "-- Step 2: a thread for every connection"
start_server step2-server Step2ThreadEach
silent step2-silent
run_shell step2-health "$TIMED http://127.0.0.1:$P/health"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/step2-silent.txt" "$TRANSCRIPTS/step2-server.txt"
observe "$TRANSCRIPTS/step2-health.txt" '^UP   \(after 0\.[0-4][0-9]* s\)$' "with a thread per connection the health check no longer waits for the silent client"

echo "-- Break it: a thousand clients with nothing to say"
start_server idle-server Step2ThreadEach
run_shell idle-clients "java -cp $OUT IdleClients 1000 $P"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/idle-clients.txt" '^opened 1000 silent connections in [0-9]+\.[0-9] s$' "IdleClients opens a thousand silent connections"
observe "$TRANSCRIPTS/idle-server.txt" '^accepted 250 connections, live threads: 251$' "250 connections, 250 connection threads plus main"
observe "$TRANSCRIPTS/idle-server.txt" '^accepted 1000 connections, live threads: (7[5-9][0-9]|[89][0-9][0-9]|1001)$' "a thousand connections, one thread each, minus any that already timed out"

echo "-- Break it again: who is counting?"
run_shell lost-update "java -cp $OUT LostUpdateLab"
observe "$TRANSCRIPTS/lost-update.txt" '^plain\+\+ twice a million times: [0-9]+   \([0-9]+ lost\)$' "two threads increment a plain field; the loss is whatever this run produced"
observe "$TRANSCRIPTS/lost-update.txt" '^read, wait for the other, write: 1$' "the forced interleaving loses exactly one of two updates"
observe "$TRANSCRIPTS/lost-update.txt" '^incrementAndGet from two threads: 2$' "incrementAndGet loses none"

echo "-- Step 2: ConcurrentServer with a limit of two"
start_server concurrent-server RunConcurrent 2
silent concurrent-silent-1; FIRST=$LAST_PID
run_shell concurrent "$TIMED http://127.0.0.1:$P/health"
silent concurrent-silent-2; SECOND=$LAST_PID
run_shell concurrent "curl -sS http://127.0.0.1:$P/health   # two silent clients hold both places"
wait_exit "$FIRST"; wait_exit "$SECOND"
run_shell concurrent "curl -sS -w '\n' http://127.0.0.1:$P/stats"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS"/concurrent-silent-?.txt
observe "$TRANSCRIPTS/concurrent.txt" '^UP   \(after 0\.[0-4][0-9]* s\)$' "with one place free the health check is immediate"
observe "$TRANSCRIPTS/concurrent.txt" '^curl: \((52|56)\) (Empty reply from server|Recv failure: Connection reset by peer)$' "with none free, the third connection is closed without a reply"
observe "$TRANSCRIPTS/concurrent.txt" '^admitted=4 rejected=1 active=1$' "the server's counters record four admissions and one refusal"

echo "-- What is a waiting thread doing?"
start_server thread-state-server RunConcurrent 2
silent thread-state-silent
run_shell thread-state "jcmd $SERVER Thread.print | grep -A1 loom-connection"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS/thread-state-silent.txt" "$TRANSCRIPTS/thread-state-server.txt"
observe "$TRANSCRIPTS/thread-state.txt" '^"loom-connection-0"' "the silent client's connection thread is loom-connection-0"
observe "$TRANSCRIPTS/thread-state.txt" '^   java\.lang\.Thread\.State: RUNNABLE$' "blocked in a socket read, it reports RUNNABLE"

chapter_end
