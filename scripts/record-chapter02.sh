#!/usr/bin/env bash
# Chapter 2: nine programs, from reading until the blank line to FrameReader and LoomServer v0.2.
source "$(dirname "$0")/lib.sh"
chapter_begin 02
source "$REPO_ROOT/scripts/part1-helpers.sh"

run_shell compile "javac --release 21 -Xlint:all -d $BUILD/steps chapter02/steps/*.java"
[[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
run_shell framereader-identical "cmp chapter02/steps/FrameReader.java source/FrameReader.java && echo identical"
observe "$TRANSCRIPTS/framereader-identical.txt" '^identical$' "chapter02/steps/FrameReader.java is byte for byte the class in source/"

# start_server NAME CLASS: starts a step server on a fresh port and sets P and SERVER.
start_server() {
  P=$(free_port)
  start_bg "$1" java -cp "$BUILD/steps" "$2" "$P"; SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$1.txt" 'listening on'
}
TWO_PIECES="(printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1"
FLOOD="head -c 3000000 /dev/zero | tr '\0' 'a' | nc 127.0.0.1"

# slow_client_with_health PREFIX: SlowClient sends one byte every 200 ms; a health check follows it.
slow_client_with_health() {
  start_bg "$1-slow-client" java -cp "$BUILD/steps" SlowClient 200 "$P"; local slow=$LAST_PID
  wait_log "$TRANSCRIPTS/$1-slow-client.txt" 'connected, sending'
  sleep 0.1
  run_shell "$1-health" "curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:$P/health  # started as soon as the slow client had connected"
  wait_exit "$slow" 20
}

echo "-- Step 1: why not just keep reading?"
start_server step1-server Step1UntilBlankLine
run_shell step1-two-pieces "$TWO_PIECES $P"
observe "$TRANSCRIPTS/step1-two-pieces.txt" '^HTTP/1\.1 200 OK' "the request in two pieces is served"
slow_client_with_health step1
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/step1-server.txt"
observe "$TRANSCRIPTS/step1-server.txt" '^  header complete after 2 read\(s\), 40 bytes \[8, 32\]$' "the header arrived in two reads of 8 and 32 bytes"
observe "$TRANSCRIPTS/step1-slow-client.txt" '^sent 41 of 41 bytes, one every 200 ms$' "the slow client sends all 41 bytes"
observe "$TRANSCRIPTS/step1-slow-client.txt" '^reply after ([6-9]|1[0-2])\.[0-9] s: HTTP/1\.1 200 OK$' "and is served after about eight seconds"
observe "$TRANSCRIPTS/step1-server.txt" '^  header complete after 41 read\(s\), 41 bytes$' "41 reads, each within the per-read timeout"
observe "$TRANSCRIPTS/step1-health.txt" '^answered after ([6-9]|1[0-2])\.[0-9]+ s$' "the health check behind it waits about eight seconds"

echo "-- Step 2: how long may a whole request take?"
start_server step2-server Step2Budget
slow_client_with_health step2
observe "$TRANSCRIPTS/step2-slow-client.txt" '^sent ([89]|1[0-3]) of 41 bytes, one every 200 ms$' "the slow client is cut off with about a quarter of its request sent"
observe "$TRANSCRIPTS/step2-slow-client.txt" '^reply after (1\.[89]|2\.[0-9]) s: HTTP/1\.1 408 Request Timeout$' "after about two seconds, and told why"
observe "$TRANSCRIPTS/step2-health.txt" '^answered after (1\.[5-9]|2\.[0-9])[0-9]* s$' "the health check behind it waits about two seconds, not eight"
echo "-- Break it: a header that never ends"
run_shell step2-flood "$FLOOD $P"
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/step2-server.txt"
observe "$TRANSCRIPTS/step2-flood.txt" '^HTTP/1\.1 408 Request Timeout' "the flood is cut off by the budget"
observe "$TRANSCRIPTS/step2-server.txt" '^  stopped reading after [0-9]+ read\(s\), [0-9]{7} bytes$' "after the server had kept millions of bytes"

echo "-- Step 3: how much is a server prepared to keep?"
start_server step3-server Step3Limit
run_shell step3-flood "for i in 1 2 3 4 5; do $FLOOD $P | head -1; echo \"run \$i done\"; done"
sleep 0.5
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/step3-server.txt"
run_shell step3-refusals "echo \"\$(grep -c 'header over 8192 bytes' chapter02/steps/transcripts/step3-server.txt) refusals logged by the server\""
observe "$TRANSCRIPTS/step3-flood.txt" '^run 5 done$' "five floods in a row, none of them waits for the budget"
observe "$TRANSCRIPTS/step3-refusals.txt" '^5 refusals logged by the server$' "the server refused all five after 8,192 bytes"

echo "-- Break it: what happened to the bytes after the blank line?"
run_shell step4-leftover "java -cp $BUILD/steps Step4Leftover"
observe "$TRANSCRIPTS/step4-leftover.txt" '^first call : GET /first HTTP/1\.1  \(40 bytes\)$' "the first call returns the first request"
observe "$TRANSCRIPTS/step4-leftover.txt" '^second call: nothing\. End of stream\.$' "the second request was read ahead and lost"

echo "-- Step 5: where should the leftover bytes live?"
run_shell step5-reader "java -cp $BUILD/steps Step5Reader"
observe "$TRANSCRIPTS/step5-reader.txt" '^  second call: GET /second HTTP/1\.1  \(41 bytes\)$' "a reader that keeps its buffer returns the second request"
observe "$TRANSCRIPTS/step5-reader.txt" '^  81 of 81 ways gave the same two requests\.$' "however the 81 bytes are cut"

echo "-- FrameReader: the reader LoomServer keeps"
run_shell framelab "java -cp $BUILD/steps FrameLab"
observe "$TRANSCRIPTS/framelab.txt" '^header, 3-byte body, header, clean end: 103 of 103 fragmentations gave the same frames$' "103 of 103 fragmentations give the same frames"
observe "$TRANSCRIPTS/framelab.txt" '^header of 27 bytes, limit 26: TooLarge$' "a header one byte over the limit is TooLarge"
observe "$TRANSCRIPTS/framelab.txt" '^end of stream inside a header: EOFException \(Incomplete header\)$' "a clean end and an end inside a header are told apart"
observe "$TRANSCRIPTS/framelab.txt" '^a read that outlasts a 20 ms budget: SocketTimeoutException$' "a read that outlasts the budget is refused"

echo "-- Version 0.2"
start_server v02-server LoomServer
run_shell v02-two-pieces "$TWO_PIECES $P"
slow_client_with_health v02
run_shell v02-flood "$FLOOD $P | head -1; echo done"
run_shell v02-not-http "printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 $P"
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/v02-server.txt"
observe "$TRANSCRIPTS/v02-two-pieces.txt" '^HTTP/1\.1 200 OK' "version 0.2 serves the request in two pieces"
observe "$TRANSCRIPTS/v02-slow-client.txt" '^reply after (1\.[89]|2\.[0-9]) s: HTTP/1\.1 408 Request Timeout$' "cuts the slow client off after two seconds"
observe "$TRANSCRIPTS/v02-health.txt" '^answered after (1\.[5-9]|2\.[0-9])[0-9]* s$' "and the health check behind it waits two seconds"
observe "$TRANSCRIPTS/v02-not-http.txt" '^Hello World' "and still answers DELETE /hello WHATEVER with Hello World"

chapter_end
