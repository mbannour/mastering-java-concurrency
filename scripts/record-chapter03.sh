#!/usr/bin/env bash
# Chapter 3: thirteen programs, from a three-word check to a strict parser and LoomServer v0.3.
source "$(dirname "$0")/lib.sh"
chapter_begin 03
source "$REPO_ROOT/scripts/part1-helpers.sh"

run_shell compile "javac --release 21 -Xlint:all -d $BUILD/steps chapter03/steps/*.java"
[[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
for shared in FrameReader HttpResponse; do
  cmp -s "chapter03/steps/$shared.java" "source/$shared.java" || { echo "$shared.java differs from source/" >&2; exit 1; }
done

start_server() {
  P=$(free_port)
  start_bg "$1" java -cp "$BUILD/steps" "$2" "$P"; SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$1.txt" 'listening on'
}
URL=""
NO_HOST="printf 'GET /hello HTTP/1.1\r\n\r\n' | nc 127.0.0.1"
TWO_LENGTHS="printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\nContent-Length: 50\r\n\r\n' | nc 127.0.0.1"
PIPELINED="printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nConnection: keep-alive\r\n\r\nGET /health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' | nc 127.0.0.1"
LONG_TARGET=$(printf 'a%.0s' $(seq 3000))

echo "-- Step 1: which of the three words matter?"
start_server step1-server Step1Method
run_shell step1-requests "printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 $P | head -1"
run_shell step1-requests "printf 'DELETE /hello HTTP/1.1\r\nHost: localhost\r\n\r\n' | nc 127.0.0.1 $P"
run_shell step1-requests "curl -sS http://127.0.0.1:$P/hello"
run_shell step1-remains "$NO_HOST $P | head -1"
run_shell step1-remains "$TWO_LENGTHS $P | head -1"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step1-requests.txt" '^HTTP/1\.1 400 Bad Request' "the request that is not HTTP/1.1 is refused with 400"
observe "$TRANSCRIPTS/step1-requests.txt" '^HTTP/1\.1 405 Method Not Allowed' "DELETE is refused with 405"
observe "$TRANSCRIPTS/step1-requests.txt" '^Allow: GET' "and the reply says which method would work"
observe_count "$TRANSCRIPTS/step1-remains.txt" '^HTTP/1\.1 200 OK' 2 "a request without Host and one with two lengths are both served"

echo "-- Step 2: what may a header field look like?"
start_server step2-server Step2Fields
run_shell step2-requests "$NO_HOST $P | head -1"
run_shell step2-requests "$TWO_LENGTHS $P | head -1"
run_shell step2-requests "printf 'GET /hello HTTP/1.1\r\nHost : localhost\r\n\r\n' | nc 127.0.0.1 $P | head -1"
run_shell step2-requests "curl -sS http://127.0.0.1:$P/hello"
stop_bg "$SERVER"
observe_count "$TRANSCRIPTS/step2-requests.txt" '^HTTP/1\.1 400 Bad Request' 3 "no Host, two lengths and a space before the colon are all refused"
observe "$TRANSCRIPTS/step2-requests.txt" '^Hello World$' "an ordinary request is still served"

echo "-- Step 3: who should know what?"
run_shell copylab "java -cp $BUILD/steps CopyLab"
observe "$TRANSCRIPTS/copylab.txt" '^careless record, after the caller changed its own array: jello$' "a careless record changes when the caller changes its array"
observe "$TRANSCRIPTS/copylab.txt" '^careless record, after a reader changed what it was given: cello$' "and when a reader changes what the accessor returned"
observe "$TRANSCRIPTS/copylab.txt" '^HttpRequest, after the same two changes: hello$' "HttpRequest copies on the way in and on the way out"
observe "$TRANSCRIPTS/copylab.txt" '^HttpRequest\.headers\(\)\.put: UnsupportedOperationException$' "and its header map cannot be changed"
start_server step3-server Step3Messages
run_shell step3-requests "$NO_HOST $P | head -1"
run_shell step3-requests "curl -sS -w '\n' http://127.0.0.1:$P/hello"
run_shell step3-requests "curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:$P/\$(printf 'a%.0s' \$(seq 3000))"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step3-requests.txt" '^HTTP/1\.1 400 Bad Request' "the same refusal as Step 2"
observe "$TRANSCRIPTS/step3-requests.txt" '^404$' "a 3,000-character target is looked up and answered 404"

echo "-- Break it: how long is a number?"
run_shell lengthlab "java -cp $BUILD/steps LengthLab"
observe "$TRANSCRIPTS/lengthlab.txt" '^   digits, checked after   -> 5   accepted$' "accumulating first wraps 4294967301 to 5 and accepts it"
observe "$TRANSCRIPTS/lengthlab.txt" '^   Integer\.parseInt        -> NumberFormatException$' "Integer.parseInt throws for a number too large for an int"
observe_count "$TRANSCRIPTS/lengthlab.txt" '^   digits, checked before  -> refused$' 3 "checking before each step refuses every length over the limit"

echo "-- Step 4: what will the server accept, exactly?"
start_server step4-server Step4Strict
run_shell step4-limits "curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:$P/\$(printf 'a%.0s' \$(seq 3000))"
run_shell step4-limits "(printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\n'; for i in \$(seq 70); do printf 'X-%s: 1\r\n' \$i; done; printf '\r\n') | nc 127.0.0.1 $P | head -1"
run_shell step4-bodies "curl -sS -w '\n' -d hello http://127.0.0.1:$P/echo"
run_shell step4-bodies "printf 'POST /echo HTTP/1.1\r\nHost: localhost\r\nContent-Length: 4294967301\r\n\r\nhello' | nc 127.0.0.1 $P | head -1"
run_shell step4-bodies "printf 'GET /hello HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\n\r\nhello' | nc 127.0.0.1 $P | head -1"
run_shell step4-bodies "curl -sS -o /dev/null -w '%{http_code}\n' -H 'Transfer-Encoding: chunked' -d hello http://127.0.0.1:$P/echo"
run_shell step4-bodies "curl -sS -o /dev/null -w '%{http_code}\n' -H 'Expect: 100-continue' -d hello http://127.0.0.1:$P/echo"
run_shell step4-bodies "curl -sS -I http://127.0.0.1:$P/hello"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step4-limits.txt" '^414$' "the 3,000-character target is refused with 414"
observe "$TRANSCRIPTS/step4-limits.txt" '^HTTP/1\.1 431 Request Header Fields Too Large' "seventy fields are refused with 431"
observe "$TRANSCRIPTS/step4-bodies.txt" '^hello$' "a five-byte body is read and echoed"
observe "$TRANSCRIPTS/step4-bodies.txt" '^HTTP/1\.1 413 Content Too Large' "the four-gigabyte length is refused with 413, not read as 5"
observe_count "$TRANSCRIPTS/step4-bodies.txt" '^(HTTP/1\.1 400 Bad Request|400$)' 2 "a body where none is expected, and a chunked body, are both 400"
observe "$TRANSCRIPTS/step4-bodies.txt" '^417$' "a client asking permission to send is told 417"
observe "$TRANSCRIPTS/step4-bodies.txt" '^Content-Length: 11' "HEAD announces eleven bytes and sends none"

echo "-- Break it: two requests, one connection"
run_shell pipelinelab "java -cp $BUILD/steps PipelineLab"
observe "$TRANSCRIPTS/pipelinelab.txt" '^   new reader per request: /hello, then nothing \(end of stream\)$' "a fresh reader finds nothing where the second request was"
observe "$TRANSCRIPTS/pipelinelab.txt" '^   one reader for both:    both requests seen in 124 of 124 cases$' "one reader sees both requests however the stream is cut"
start_server step5-server Step5FreshReader
run_shell step5-pipelined "$PIPELINED $P | grep -E '^(HTTP|Hello|UP)'"
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/step5-server.txt"
observe "$TRANSCRIPTS/step5-pipelined.txt" 'Hello WorldHTTP/1\.1 (408 Request Timeout|400 Bad Request)' "over the network the second request goes unanswered"

echo "-- Version 0.3"
start_server v03-server LoomServer
run_shell v03-pipelined "$PIPELINED $P | grep -E '^(HTTP|Hello|UP)'"
run_shell v03-keep-alive "curl -sS -H 'Connection: keep-alive' -w '%{http_code} new connections: %{num_connects}\n' -o /dev/null http://127.0.0.1:$P/hello -o /dev/null http://127.0.0.1:$P/health -o /dev/null http://127.0.0.1:$P/hello -o /dev/null http://127.0.0.1:$P/health -o /dev/null http://127.0.0.1:$P/hello"
run_shell v03-requests "curl -sS -w '\n' -d 'hello again' http://127.0.0.1:$P/echo"
run_shell v03-requests "printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 $P | head -1"
stop_bg "$SERVER"
observe_count "$TRANSCRIPTS/v03-pipelined.txt" 'HTTP/1\.1 200 OK' 2 "version 0.3 answers both pipelined requests"
observe "$TRANSCRIPTS/v03-pipelined.txt" '^UP$' "in order, on one connection"
observe_count "$TRANSCRIPTS/v03-keep-alive.txt" '^200 new connections: 0$' 3 "four requests share the first connection"
observe_count "$TRANSCRIPTS/v03-keep-alive.txt" '^200 new connections: 1$' 2 "and the fifth needs a new one"
observe "$TRANSCRIPTS/v03-requests.txt" '^HTTP/1\.1 400 Bad Request' "the request that opened the chapter is refused"

chapter_end
