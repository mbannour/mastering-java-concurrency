#!/usr/bin/env bash
# Chapter 19: five programs, from a selector that discards everything to NioServer v0.19.
source "$(dirname "$0")/lib.sh"
chapter_begin 19
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"

cmp -s chapter19/src/NioServer.java source/NioServer.java || { echo "chapter19/src/NioServer.java differs from source/" >&2; exit 1; }
compile_part5_steps

echo "-- Step 1: a thousand silent clients against one selector thread"
P=$(free_port)
start_bg step1-server java -cp "$CP" Step1Selector "$P"; SERVER=$LAST_PID
wait_port "$P"
# IdleClients holds its connections until the server closes them; this server never does.
start_bg step1-clients java -cp "$CP" IdleClients 1000 "$P"; CLIENTS=$LAST_PID
wait_log "$TRANSCRIPTS/step1-clients.txt" '^opened 1000 silent connections'
wait_log "$TRANSCRIPTS/step1-server.txt" '^holding 1000 open connections'
stop_bg "$CLIENTS"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step1-clients.txt" '^opened 1000 silent connections in [0-9]+\.[0-9] s$' "IdleClients opens a thousand silent connections"
observe_count "$TRANSCRIPTS/step1-server.txt" '^holding (250|500|750|1000) open connections, live threads: [0-9]+$' 4 "the selector thread holds 250, 500, 750 and 1000 of them"
observe_count "$TRANSCRIPTS/step1-server.txt" 'live threads: [0-9]$' 4 "the JVM's thread count stays in single figures at every step: one thread of ours and a handful of the JVM's"

echo "-- Step 2: where do half-read bytes live?"
run_shell bufferlab "java -cp $CP BufferLab"
observe "$TRANSCRIPTS/bufferlab.txt" '^flip\(\) +position=0   limit=6   capacity=16  remaining=6$' "flip() sets the limit to where filling stopped and the position to zero"
observe "$TRANSCRIPTS/bufferlab.txt" '^compact\(\) +position=3   limit=16  capacity=16  remaining=13$' "compact() keeps the three unread bytes and returns to filling"
observe "$TRANSCRIPTS/bufferlab.txt" "^after clear\(\), byte 0 is still ' ': clear\(\) erases nothing$" "clear() resets the indices and erases nothing"

echo "-- Step 3: the write that did not finish"
run_shell shortwritelab "java -cp $CP ShortWriteLab"
observe "$TRANSCRIPTS/shortwritelab.txt" '^asked to write 8,388,608 bytes; write\(\) returned [1-9][0-9,]*(, then [1-9][0-9,]*)*, and then 0$' "a non-blocking write takes part of the response and then returns 0, with no exception"
observe "$TRANSCRIPTS/shortwritelab.txt" '^a server that stops here has sent [0-9]{1,2}% of the response$' "treating write as sent would deliver a truncated response"
observe "$TRANSCRIPTS/shortwritelab.txt" '^keeping the remainder and writing again when there is room: 8,388,608 bytes received$' "keeping the buffer and writing again on OP_WRITE delivers every byte"
observe "$TRANSCRIPTS/shortwritelab.txt" '^  \(it took more than one write: true\)$' "it took more than one write"

echo "-- Version 0.19: NioServer with a thousand silent connections"
P=$(free_port)
start_bg nio-server java -cp "$CP" RunNio "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/nio-server.txt" '^NIO loopback port'
start_bg nio-clients java -cp "$CP" IdleClients 1000 "$P"; CLIENTS=$LAST_PID
wait_log "$TRANSCRIPTS/nio-clients.txt" '^opened 1000 silent connections'
run_shell nio-session "curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/health"
count_threads nio-session "$SERVER"
wait_exit "$CLIENTS" 20
stop_bg "$SERVER"
observe "$TRANSCRIPTS/nio-clients.txt" '^opened 1000 silent connections in [0-9]+\.[0-9] s$' "a thousand silent connections are opened against NioServer"
observe "$TRANSCRIPTS/nio-session.txt" '^UP   \(after 0\.[0-4][0-9]* s\)$' "the health check is answered at once while they are open"
observe "$TRANSCRIPTS/nio-session.txt" '^[1-3]?[0-9]$' "the whole JVM, counted by jcmd, has a few tens of threads at most, not a thousand"

chapter_end
