#!/usr/bin/env bash
# Chapter 4: twelve programs, from a route table to a frozen Router, ManagedServer and LoomServer v0.4.
source "$(dirname "$0")/lib.sh"
chapter_begin 04
source "$REPO_ROOT/scripts/part1-helpers.sh"

run_shell compile "javac --release 21 -Xlint:all -d $BUILD/steps chapter04/steps/*.java"
[[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
for shared in FrameReader HttpResponse ManagedServer; do
  cmp -s "chapter04/steps/$shared.java" "source/$shared.java" || { echo "$shared.java differs from source/" >&2; exit 1; }
done
for snapshot in HttpRequest HttpParser; do
  cmp -s "chapter04/steps/$snapshot.java" "chapter03/steps/$snapshot.java" || { echo "$snapshot.java differs from chapter03/steps/" >&2; exit 1; }
done

start_server() {
  P=$(free_port)
  start_bg "$1" java -cp "$BUILD/steps" "$2" "$P"; SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$1.txt" 'listening on'
}

echo "-- Step 1: why is a new route a change to the server?"
start_server step1-server Step1Table
run_shell step1-requests "curl -sS -w '\n' http://127.0.0.1:$P/version"
run_shell step1-requests "curl -sS -i -X POST http://127.0.0.1:$P/version | grep -E '^(HTTP|Allow)'"
observe "$TRANSCRIPTS/step1-requests.txt" '^0\.4$' "/version is served from the table"
observe "$TRANSCRIPTS/step1-requests.txt" '^Allow: GET, HEAD' "a POST to it is refused with an Allow list read off the table"

echo "-- Break it: one handler with a bug"
run_shell step1-fail "curl -sS http://127.0.0.1:$P/fail"
wait_exit "$SERVER"
run_shell step1-fail "curl -sS http://127.0.0.1:$P/health"
observe "$TRANSCRIPTS/step1-fail.txt" '\(52\) Empty reply from server' "the client that asked for /fail gets nothing"
observe "$TRANSCRIPTS/step1-fail.txt" "\(7\) Failed to connect to 127\.0\.0\.1 port $P" "the next client cannot connect"
observe "$TRANSCRIPTS/step1-server.txt" '^Exception in thread "main" java\.lang\.IllegalStateException: a bug in this handler$' "the unchecked exception ended main, and the JVM with it"

echo "-- Break it again: who else can change the table?"
run_shell freezelab "java -cp $BUILD/steps FreezeLab"
observe "$TRANSCRIPTS/freezelab.txt" '^same map:       GET /b -> 200   POST /a -> 200$' "sharing the map lets every later change reach the server"
observe "$TRANSCRIPTS/freezelab.txt" '^outer copy:     GET /b -> 404   POST /a -> 200$' "an outer copy hides the new path but not the new method"
observe "$TRANSCRIPTS/freezelab.txt" '^Router\.build\(\): GET /b -> 404   POST /a -> 405$' "Router.build() copies both levels"
observe "$TRANSCRIPTS/freezelab.txt" '^registering GET /a twice: Duplicate route$' "a duplicate route is a configuration error"

echo "-- Step 2: a table that cannot change, and a server that survives its handlers"
start_server step2-server Step2Boundary
run_shell step2-requests "curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:$P/fail"
run_shell step2-requests "curl -sS -w '\n' http://127.0.0.1:$P/health"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/step2-requests.txt" '^500$' "the faulty route now costs one client a 500"
observe "$TRANSCRIPTS/step2-requests.txt" '^UP$' "and the next client is served"
observe "$TRANSCRIPTS/step2-server.txt" '^Handler failed: java\.lang\.IllegalStateException: a bug in this handler$' "the failure is reported at the boundary"

echo "-- How do you stop a server?"
run_shell naive-close "java -cp $BUILD/steps Step3NaiveClose"
observe "$TRANSCRIPTS/naive-close.txt" '^   run\(\) threw SocketException: Socket closed$' "an idle naive server stops by throwing"
observe "$TRANSCRIPTS/naive-close.txt" '^   the client sees nothing: the connection is still open$' "closing the listener does not touch the connection being served"
observe "$TRANSCRIPTS/naive-close.txt" '^   run\(\) eventually threw SocketException: Socket is closed$' "run() ends only after the silent client's budget runs out"

echo "-- Step 3: what must the two threads agree on?"
run_shell lifecycle-lab "java -cp $BUILD/steps LifecycleLab"
observe_count "$TRANSCRIPTS/lifecycle-lab.txt" '^   run\(\) returned normally$' 2 "ManagedServer's run() returns normally after close()"
observe_count "$TRANSCRIPTS/lifecycle-lab.txt" '^   the client sees end of stream$' 2 "close() closes the connection being served"
observe "$TRANSCRIPTS/lifecycle-lab.txt" '^   run\(\) a second time: IllegalStateException$' "a server runs once"
observe "$TRANSCRIPTS/lifecycle-lab.txt" '^   run\(\) 300 ms later: still running$' "closing is not cancelling: the waiting handler keeps run() going"
observe "$TRANSCRIPTS/lifecycle-lab.txt" '^   run\(\) once the handler is released: returned normally$' "until the handler cooperates"

echo "-- Version 0.4"
start_server v04-server LoomServer
run_shell v04-requests "curl -sS -w '\n' http://127.0.0.1:$P/hello"
run_shell v04-requests "curl -sS -o /dev/null -w '%{http_code}\n' -X POST http://127.0.0.1:$P/hello"
run_shell v04-requests "curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:$P/nowhere"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v04-requests.txt" '^Hello World$' "version 0.4 serves /hello through the router"
observe "$TRANSCRIPTS/v04-requests.txt" '^405$' "refuses the wrong method with 405"
observe "$TRANSCRIPTS/v04-requests.txt" '^404$' "and an unknown path with 404"

chapter_end
