#!/usr/bin/env bash
# Chapter 21: three programs, from one watched asynchronous read to AioServer v0.21.
source "$(dirname "$0")/lib.sh"
chapter_begin 21
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"

cmp -s chapter21/steps/IdleClients.java chapter19/steps/IdleClients.java || { echo "IdleClients.java differs from chapter19/steps/" >&2; exit 1; }
cmp -s chapter21/src/AioServer.java source/AioServer.java || { echo "chapter21/src/AioServer.java differs from source/" >&2; exit 1; }
compile_part5_steps

echo "-- One asynchronous read, watched"
run_shell completionlab "java -cp $CP CompletionLab"
observe "$TRANSCRIPTS/completionlab.txt" '^read\(\) returned after about 0 ms, on thread main; buffer\.position\(\) = 0$' "read() returns at once on main with the buffer still empty: an operation was submitted"
observe "$TRANSCRIPTS/completionlab.txt" '^a second read while the first is outstanding: ReadPendingException$' "a second read while the first is outstanding is refused"
observe "$TRANSCRIPTS/completionlab.txt" '^completed\(5, "my context"\) after about [34]00 ms, on thread aio-[01]; buffer\.position\(\) = 5$' "completed runs about 300 ms later on a group thread, with the count and the context"
observe "$TRANSCRIPTS/completionlab.txt" '^read with a 200 ms limit, silent client: failed\(InterruptedByTimeoutException\) after about [23]00 ms$' "a read with a time limit on a silent client ends in failed with InterruptedByTimeoutException"

echo "-- Version 0.21: AioServer with a thousand silent connections"
P=$(free_port)
start_bg aio-server java -cp "$CP" RunAio "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/aio-server.txt" '^AIO loopback port'
start_bg aio-clients java -cp "$CP" IdleClients 1000 "$P"; CLIENTS=$LAST_PID
wait_log "$TRANSCRIPTS/aio-clients.txt" '^opened 1000 silent connections'
run_shell aio-session "curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/health"
count_threads aio-session "$SERVER"
count_threads aio-threads "$SERVER" aio-
wait_exit "$CLIENTS" 20
stop_bg "$SERVER"
observe "$TRANSCRIPTS/aio-clients.txt" '^opened 1000 silent connections in [0-9]+\.[0-9] s$' "a thousand silent connections are opened against AioServer"
observe "$TRANSCRIPTS/aio-session.txt" '^UP   \(after 0\.[0-4][0-9]* s\)$' "the health check is answered at once"
observe "$TRANSCRIPTS/aio-session.txt" '^[1-3]?[0-9]$' "the whole JVM, counted by jcmd, has a few tens of threads at most, not a thousand"
observe "$TRANSCRIPTS/aio-threads.txt" '^2$' "and exactly two of them, the group's aio- threads, run every handler"

chapter_end
