#!/usr/bin/env bash
# Chapter 25: three programs and StepContainer v1.0 (source/). FilterLab is deterministic; ContainerLab and
# KeepAliveDrainLab are their own clients; StepContainer is then driven with curl.
source "$(dirname "$0")/lib.sh"
chapter_begin 25
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"
source "$REPO_ROOT/scripts/part6-helpers.sh"

cmp -s chapter25/src/StepContainer.java source/StepContainer.java || { echo "chapter25/src/StepContainer.java differs from source/" >&2; exit 1; }
compile_part6_steps

# joined FILE: the transcript's output lines joined with '~', so that an observation can check their order.
joined() { grep -v '^\$ ' "$1" | tr '\n' '~' >"$BUILD/$(basename "$1" .txt).joined"; echo "$BUILD/$(basename "$1" .txt).joined"; }

echo "-- Step 1: a chain of filters is a nest of calls"
run_display filterlab "java -cp out FilterLab" java -cp "$CP" FilterLab
F=$(joined "$TRANSCRIPTS/filterlab.txt")
observe "$F" '^filters A, B around the endpoint:~   A enters~   B enters~   endpoint runs~   B exits~   A exits~   -> status 200~' "in, in, work, out, out: A enters, B enters, the endpoint runs, B exits, A exits, status 200"
observe "$F" '~filter B answers without calling next:~   A enters~   B refuses~   A exits~   -> status 403~$' "B refuses without calling next: the endpoint never runs, A still unwinds, status 403"

echo "-- Step 3: stopping with and without dropping"
run_display containerlab "java -cp out ContainerLab" java -cp "$CP" ContainerLab
observe "$TRANSCRIPTS/containerlab.txt" '^VirtualServer\.close\(\) with a request in progress:   the client got no reply$' "VirtualServer.close() drops a request in progress: no reply"
observe "$TRANSCRIPTS/containerlab.txt" '^container draining, a new connection:               no reply$' "while the container drains, a new connection gets nothing"
observe "$TRANSCRIPTS/containerlab.txt" '^shutdownGracefully\(2 s\) with a request in progress: returned true after 0\.[5-9] s; the client got 200 OK$' "shutdownGracefully waits for the admitted request, which is answered 200, and returns true"
observe "$TRANSCRIPTS/containerlab.txt" '^configuration version 1:  /overview 200 OK, /health 200 OK "UP"$' "under configuration version 1 both routes answer"
observe "$TRANSCRIPTS/containerlab.txt" '^version 2 \(maintenance\):  /overview 503 Service Unavailable "Maintenance", /health 200 OK "UP"$' "after the reload the maintenance filter refuses /overview; /health is not behind it"
observe "$TRANSCRIPTS/containerlab.txt" '^application dispatches recorded: 4, failed: 1$' "telemetry recorded four application dispatches, the 503 as failed"

echo "-- Step 3: what the drain does not do"
run_display keepalive-drain "java -cp out KeepAliveDrainLab" java -cp "$CP" KeepAliveDrainLab
observe "$TRANSCRIPTS/keepalive-drain.txt" '^a connection closed after its response: +shutdownGracefully\(0\.5 s, 1 s\) returned true after 0\.[0-2] s$' "with no connection left open the drain returns at once"
observe "$TRANSCRIPTS/keepalive-drain.txt" '^an idle keep-alive connection, still open: +shutdownGracefully\(0\.5 s, 1 s\) returned true after 0\.[5-8] s$' "an idle keep-alive connection holds the drain for the whole grace interval, until the forced phase closes it"

echo "-- Step 4: the whole thing"
P=$(free_port)
start_quiet stepcontainer java -cp "$CP" StepContainer "$P"; SERVER=$LAST_PID
wait_log "$BUILD/stepcontainer.log" '^StepContainer listening on'
run_shell container-session "curl -s http://127.0.0.1:$P/health; echo"
run_shell container-session "curl -s http://127.0.0.1:$P/overview; echo"
run_shell container-session "curl -s http://127.0.0.1:$P/ready; echo"
run_shell container-session "curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:$P/nothing"
run_shell container-session "curl -s http://127.0.0.1:$P/metrics"
stop_bg "$SERVER"
S=$(joined "$TRANSCRIPTS/container-session.txt")
observe "$TRANSCRIPTS/container-session.txt" '^UP$' "/health answers UP"
observe "$TRANSCRIPTS/container-session.txt" '^([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}) \| profile:\1 \| activity:\1$' "/overview: the same request id in all three fields"
observe "$TRANSCRIPTS/container-session.txt" '^READY$' "/ready answers READY"
observe "$TRANSCRIPTS/container-session.txt" '^404$' "an unknown path is a 404"
observe "$S" '~started=5~active=1~completed=4~failed=0~observations=5~$' "/metrics: five dispatches started, the metrics request itself still active, four completed, none failed"

chapter_end
