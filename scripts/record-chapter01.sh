#!/usr/bin/env bash
# Chapter 1: six programs, from a listening socket to LoomServer v0.1.
source "$(dirname "$0")/lib.sh"
chapter_begin 01
source "$REPO_ROOT/scripts/part1-helpers.sh"

STEP_FILES=("$STEPS"/Step1Listen.java "$STEPS"/Step2Read.java "$STEPS"/Step3Hello.java
            "$STEPS"/Step4Loop.java "$STEPS"/Step5Route.java "$STEPS"/LoomServer.java)
run_shell compile "javac --release 21 -Xlint:all -d $BUILD/steps chapter01/steps/*.java"
observe "$TRANSCRIPTS/compile.txt" '^\$ javac' "the six programs compile with javac --release 21 -Xlint:all"
[[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings" >&2; exit 1; }

# Steps 1 to 5 listen on 8080, as printed; each run uses a copy that listens on a free port.
run_step() {
  local class="$1" port="$2"
  with_port "$STEPS/$class.java" "$port" "$BUILD/ported/$class"
  javac "${JAVAC_FLAGS[@]}" -d "$BUILD/ported/$class" "$BUILD/ported/$class/$class.java"
  start_bg "$3" java -cp "$BUILD/ported/$class" "$class"
  wait_log "$TRANSCRIPTS/$3.txt" '[Ll]istening on'
}

echo "-- Step 1: can anything reach us?"
P=$(free_port); run_step Step1Listen "$P" step1-server
run_shell step1-curl "curl -sS http://127.0.0.1:$P/hello"
wait_exit "$LAST_PID"; mask_client_ports "$TRANSCRIPTS/step1-server.txt"
observe "$TRANSCRIPTS/step1-server.txt" '^Listening on localhost/127\.0\.0\.1:[0-9]+$' "Step 1 prints its listening address on loopback"
observe "$TRANSCRIPTS/step1-server.txt" '^Connected: /127\.0\.0\.1:[0-9]+$' "accept() returns a socket for the client's address and port"
observe "$TRANSCRIPTS/step1-server.txt" '^Done\.$' "Step 1 ends after one visitor"
observe "$TRANSCRIPTS/step1-curl.txt" '\(52\) Empty reply from server' "curl reports an empty reply"

echo "-- Step 2: what did the client actually say?"
P=$(free_port); run_step Step2Read "$P" step2-server
run_shell step2-curl "curl -sS http://127.0.0.1:$P/hello"
wait_exit "$LAST_PID"
observe "$TRANSCRIPTS/step2-server.txt" '^Read [0-9]+ bytes:$' "one read returns a byte count"
observe "$TRANSCRIPTS/step2-server.txt" '^GET /hello HTTP/1\.1' "the request line is plain text: method, target, version"
observe "$TRANSCRIPTS/step2-curl.txt" '\(52\) Empty reply from server' "curl still reports an empty reply"

echo "-- Step 3: Hello World"
P=$(free_port); run_step Step3Hello "$P" step3-server
run_shell step3-twice "curl -i -sS http://127.0.0.1:$P/hello"
wait_exit "$LAST_PID"
run_shell step3-twice "curl -sS http://127.0.0.1:$P/hello"
observe "$TRANSCRIPTS/step3-twice.txt" '^Content-Length: 12' "the first request gets a complete response announcing 12 bytes"
observe "$TRANSCRIPTS/step3-twice.txt" '^Hello World' "the body is Hello World"
observe "$TRANSCRIPTS/step3-twice.txt" "\(7\) Failed to connect to 127\.0\.0\.1 port $P" "the second request finds no listener"

echo "-- Experiment: count the wrong thing"
mkdir -p "$BUILD/accent"
sed -e 's/"Hello World\\n"/"Héllo Wörld\\n"/' \
    -e 's/"Content-Length: " + body.length/"Content-Length: " + "Héllo Wörld\\n".length()/' \
    -e "s/8080/$(free_port | tee "$BUILD/accent/port")/" "$STEPS/Step3Hello.java" >"$BUILD/accent/Step3Hello.java"
P=$(cat "$BUILD/accent/port")
javac "${JAVAC_FLAGS[@]}" -d "$BUILD/accent" "$BUILD/accent/Step3Hello.java"
start_bg accent-server java -cp "$BUILD/accent" Step3Hello
wait_log "$TRANSCRIPTS/accent-server.txt" 'Listening on'
run_shell accent "curl -sS http://127.0.0.1:$P/hello"
wait_exit "$LAST_PID"
rm -f "$TRANSCRIPTS/accent-server.txt"
observe "$TRANSCRIPTS/accent.txt" '^Héllo Wörl$' "a length counted in characters cuts the UTF-8 body short"

echo "-- Step 4: why did it stop after one visitor?"
P=$(free_port); run_step Step4Loop "$P" step4-server
run_shell step4-curls "curl -sS http://127.0.0.1:$P/hello"
run_shell step4-goodbye "curl -sS http://127.0.0.1:$P/goodbye"
run_shell step4-curls "curl -sS http://127.0.0.1:$P/"
stop_bg "$LAST_PID"; mask_client_ports "$TRANSCRIPTS/step4-server.txt"
observe "$TRANSCRIPTS/step4-server.txt" '^/127\.0\.0\.1:PORT  GET /goodbye HTTP/1\.1$' "the server stays up and logs each request line"
observe "$TRANSCRIPTS/step4-goodbye.txt" '^Hello World$' "an address the server does not know is still answered Hello World"

echo "-- Step 5: why does every address get the same answer?"
P=$(free_port); run_step Step5Route "$P" step5-server; SERVER=$LAST_PID
run_shell step5-routes "curl -i -sS http://127.0.0.1:$P/hello"
run_shell step5-routes "curl -sS http://127.0.0.1:$P/health"
run_shell step5-routes "curl -sS http://127.0.0.1:$P/goodbye"
observe "$TRANSCRIPTS/step5-routes.txt" '^UP$' "/health answers UP"
observe "$TRANSCRIPTS/step5-routes.txt" '^Not found$' "an unknown target answers Not found"

echo "-- Break it: the visitor who says nothing"
start_bg step5-silent-client nc 127.0.0.1 "$P" </dev/null; SILENT=$LAST_PID
sleep 0.5
run_shell step5-silent-health "curl -sS -v --max-time 5 http://127.0.0.1:$P/health"
observe "$TRANSCRIPTS/step5-silent-health.txt" "(Connected to|Established connection to) 127\.0\.0\.1 .*port $P" "the health check connects while the silent client holds the server"
observe "$TRANSCRIPTS/step5-silent-health.txt" 'Operation timed out after [0-9]+ milliseconds with 0 bytes received' "and receives nothing in five seconds"
stop_bg "$SILENT"
start_bg step5-silent-client nc 127.0.0.1 "$P" </dev/null; SILENT=$LAST_PID
sleep 0.5
( sleep 1; kill "$SILENT" 2>/dev/null ) &
run_shell step5-silent-closed "curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:$P/health  # the silent client is closed one second later"
wait "$!" 2>/dev/null || true
stop_bg "$SILENT"
rm -f "$TRANSCRIPTS/step5-silent-client.txt"
observe "$TRANSCRIPTS/step5-silent-closed.txt" '^answered after (0\.[7-9]|1\.|2\.[0-4])[0-9]* s$' "the reply arrives when the silent client goes away, about one second later"
stop_bg "$SERVER"

echo "-- Version 0.1: a first bound"
P=$(free_port)
start_bg v01-server java -cp "$BUILD/steps" LoomServer "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/v01-server.txt" 'listening on'
start_bg v01-silent-client nc 127.0.0.1 "$P" </dev/null; SILENT=$LAST_PID
sleep 0.2
run_shell v01-one-silent "curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:$P/health"
wait_exit "$SILENT"
observe "$TRANSCRIPTS/v01-one-silent.txt" '^answered after (1\.[2-9]|2\.[0-9])[0-9]* s$' "with one silent client the health check waits for its two-second timeout"
observe "$TRANSCRIPTS/v01-silent-client.txt" '^HTTP/1\.1 408 Request Timeout' "the silent client receives 408 Request Timeout"
observe "$TRANSCRIPTS/v01-silent-client.txt" '^Content-Length: 16' "with a 16-byte body"
for i in 1 2 3; do start_bg "v01-three-silent-$i" nc 127.0.0.1 "$P" </dev/null; sleep 0.2; done
run_shell v01-three-silent "curl -sS -w 'answered after %{time_total} s\n' http://127.0.0.1:$P/health  # three silent clients are already connected"
rm -f "$TRANSCRIPTS"/v01-three-silent-?.txt
observe "$TRANSCRIPTS/v01-three-silent.txt" '^answered after (4\.[5-9]|[5-7]\.)[0-9]* s$' "three silent clients cost three timeouts in sequence"

echo "-- Break it again: a request in two pieces"
run_shell v01-two-pieces "(printf 'GET /hel'; sleep 1; printf 'lo HTTP/1.1\r\nHost: localhost\r\n\r\n') | nc 127.0.0.1 $P"
observe "$TRANSCRIPTS/v01-two-pieces.txt" '^HTTP/1\.1 400 Bad Request' "a valid request in two pieces is answered 400"

echo "-- Break it once more: a request nobody should believe"
run_shell v01-not-http "printf 'DELETE /hello WHATEVER\r\n\r\n' | nc 127.0.0.1 $P"
observe "$TRANSCRIPTS/v01-not-http.txt" '^Hello World' "DELETE /hello WHATEVER is answered Hello World"
stop_bg "$SERVER"; mask_client_ports "$TRANSCRIPTS/v01-server.txt"
observe "$TRANSCRIPTS/v01-server.txt" '^/127\.0\.0\.1:PORT  \(silent for 2 s\)$' "the server log records each silent client"
observe "$TRANSCRIPTS/v01-server.txt" '^/127\.0\.0\.1:PORT  GET /hel$' "the server parsed only the first piece, GET /hel"
observe "$TRANSCRIPTS/v01-server.txt" '^/127\.0\.0\.1:PORT  DELETE /hello WHATEVER$' "and took DELETE /hello WHATEVER at face value"

chapter_end
