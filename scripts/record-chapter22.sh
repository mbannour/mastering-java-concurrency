#!/usr/bin/env bash
# Chapter 22: four programs and VirtualServer v0.22. PinningLab is recorded on the java on PATH and, when
# JAVA25_HOME points at a JDK 25 (or java is 25), on Java 25 as well; each half is checked against its release.
source "$(dirname "$0")/lib.sh"
chapter_begin 22
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"
source "$REPO_ROOT/scripts/part6-helpers.sh"

cmp -s chapter22/src/VirtualServer.java source/VirtualServer.java || { echo "chapter22/src/VirtualServer.java differs from source/" >&2; exit 1; }
cmp -s chapter22/steps/IdleClients.java chapter19/steps/IdleClients.java || { echo "IdleClients.java differs from chapter19/steps/" >&2; exit 1; }
compile_part6_steps

echo "-- What a waiting thread costs"
run_display manythreads "java -cp out ManyThreadsLab" java -cp "$CP" ManyThreadsLab
observe "$TRANSCRIPTS/manythreads.txt" '^ *2,000 platform threads: finished in 1\.[0-9] s; platform threads in the JVM meanwhile: 2,[0-9]{3}$' "2,000 sleeping platform threads finish in a little over a second, with over two thousand platform threads in the JVM"
observe "$TRANSCRIPTS/manythreads.txt" '^ *2,000 virtual threads:  finished in 1\.[0-9] s; platform threads in the JVM meanwhile: [0-9]{1,2}$' "2,000 virtual threads finish in about the same time with only a few tens of platform threads"
observe "$TRANSCRIPTS/manythreads.txt" '^100,000 virtual threads:  finished in [1-4]\.[0-9] s; platform threads in the JVM meanwhile: [0-9]{1,2}$' "100,000 virtual threads wait a second each, concurrently, in a few seconds, still on a few tens of platform threads"

echo "-- Step 1: 128 waiting tasks, eight platform workers or one virtual thread each"
run_display virtualthreadlab "java -cp out VirtualThreadLab" java -cp "$CP" VirtualThreadLab
observe "$TRANSCRIPTS/virtualthreadlab.txt" '^model,trial,tasks,delay_ms,elapsed_ms,peak_active$' "VirtualThreadLab prints its CSV header"
observe_count "$TRANSCRIPTS/virtualthreadlab.txt" '^platform_pool_8,[123],128,40,(6[4-9][0-9]|[7-9][0-9]{2})\.[0-9]{3},8$' 3 "eight platform workers take sixteen rounds of 40 ms (at least 640 ms) with eight tasks active, in all three trials"
observe_count "$TRANSCRIPTS/virtualthreadlab.txt" '^virtual,[123],128,40,([4-9][0-9]|1[0-9]{2})\.[0-9]{3},128$' 3 "virtual threads do all 128 waits at once, with 128 tasks active, in all three trials"

echo "-- Step 2: pinning, on the java on PATH"
run_display pinning "java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab" \
  java -Djdk.virtualThreadScheduler.parallelism=2 -cp "$CP" PinningLab
expected=$(pinning_expectation "$TRANSCRIPTS/pinning.txt")
release=$(sed -nE 's/^Java ([0-9]+), .*/\1/p' "$TRANSCRIPTS/pinning.txt")
observe "$TRANSCRIPTS/pinning.txt" '^Java [0-9]+, two carrier threads, eight virtual threads sleeping 0\.5 s while holding their own lock$' "PinningLab runs eight sleepers on two carriers"
if [[ "$expected" == 2.0 ]]; then
  observe "$TRANSCRIPTS/pinning.txt" '^   inside synchronized:    2\.[0-3] s$' "on Java $release, sleeping inside synchronized pins the carrier: two seconds, four times too long"
else
  observe "$TRANSCRIPTS/pinning.txt" '^   inside synchronized:    0\.[5-7] s$' "on Java $release, sleeping inside synchronized no longer pins (JEP 491): half a second"
fi
observe "$TRANSCRIPTS/pinning.txt" '^   inside a ReentrantLock: 0\.[5-7] s$' "inside a ReentrantLock the sleepers unmount: half a second"

if [[ -n "$JAVA25_BIN" && "$JAVA_FEATURE" != 25 ]]; then
  echo "-- Step 2: the same class files on Java 25"
  run_display pinning-java25 "\$JAVA25_HOME/bin/java -Djdk.virtualThreadScheduler.parallelism=2 -cp out PinningLab" \
    "$JAVA25_BIN/java" -Djdk.virtualThreadScheduler.parallelism=2 -cp "$CP" PinningLab
  observe "$TRANSCRIPTS/pinning-java25.txt" '^Java 25, two carrier threads, eight virtual threads sleeping 0\.5 s while holding their own lock$' "the same class files run on Java 25"
  observe "$TRANSCRIPTS/pinning-java25.txt" '^   inside synchronized:    0\.[5-7] s$' "on Java 25 synchronized takes half a second as well"
  observe "$TRANSCRIPTS/pinning-java25.txt" '^   inside a ReentrantLock: 0\.[5-7] s$' "and the ReentrantLock half is unchanged"
elif [[ "$JAVA_FEATURE" != 25 ]]; then
  echo "-- Step 2 on Java 25 skipped: set JAVA25_HOME to a JDK 25 to record it"
fi

echo "-- Step 3: the limit the pool was quietly providing"
run_display funnel "java -cp out FunnelLab" java -cp "$CP" FunnelLab
observe "$TRANSCRIPTS/funnel.txt" '^1000 virtual threads, no limit:     most callers inside the dependency at once: [1-9][0-9]{2,3}$' "with no limit, hundreds of callers are inside the dependency at once"
observe "$TRANSCRIPTS/funnel.txt" '^1000 virtual threads, Semaphore\(8\): most callers inside the dependency at once: 8$' "with a semaphore of eight, eight"

echo "-- Step 4: VirtualServer with a thousand silent connections"
P=$(free_port)
if [[ -f "$BUILD/source/ResourceRoutes.class" ]]; then
  start_bg vserver java -cp "$CP" VirtualServer "$P" 2000
else
  mkdir -p "$BUILD/harness"
  javac --release 21 -Xlint:all -Werror -cp "$BUILD/source" -d "$BUILD/harness" scripts/harness/Part6VirtualServer.java
  start_bg vserver java -cp "$CP:$BUILD/harness" Part6VirtualServer "$P" 2000
fi
SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/vserver.txt" '^VirtualServer listening on'
start_bg vclients java -cp "$CP" IdleClients 1000 "$P"; CLIENTS=$LAST_PID
wait_log "$TRANSCRIPTS/vclients.txt" '^opened 1000 silent connections'
run_shell vsession "curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/health"
count_threads vsession "$SERVER"
# Accepting can trail the clients' connects by a moment; dump until every connection has its thread (bounded).
dump="$BUILD/threads.json"
for attempt in $(seq 1 20); do
  rm -f "$dump"
  "$JCMD" "$SERVER" Thread.dump_to_file -format=json "$dump" >/dev/null
  [[ $(grep -c '"loom-vt-' "$dump" || true) -ge 1000 ]] && break
  sleep 0.2
done
{ echo "\$ jcmd <pid> Thread.dump_to_file -format=json threads.json; grep -c '\"loom-vt-' threads.json"
  grep -c '"loom-vt-' "$dump" || true; } | tee -a "$TRANSCRIPTS/vsession.txt"
wait_exit "$CLIENTS" 20
observe "$TRANSCRIPTS/vclients.txt" '^opened 1000 silent connections in [0-9]+\.[0-9] s$' "a thousand silent connections are opened against VirtualServer"
observe "$TRANSCRIPTS/vsession.txt" '^UP   \(after 0\.[0-4][0-9]* s\)$' "the health check is answered at once while they are open"
observe "$TRANSCRIPTS/vsession.txt" '^[0-9]{1,2}$' "the ordinary thread dump counts a few tens of platform threads, not a thousand"
observe "$TRANSCRIPTS/vsession.txt" '^1000$' "the JSON thread dump lists all thousand loom-vt- virtual threads"

echo "-- Step 4: a handler that blocks, and a health check a moment later"
run_shell vreport "{ curl -s -o /dev/null -w 'report: %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/report & sleep 0.1; curl -s -o /dev/null -w 'health: %{http_code} after %{time_total} s\n' http://127.0.0.1:$P/health; wait; } | $ROUND_TIMES"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/vreport.txt" '^health: 200 after 0\.[01] s$' "the health check does not wait for the blocked handler"
observe "$TRANSCRIPTS/vreport.txt" '^report: 200 after 0\.[2-4] s$' "the report takes its quarter of a second on its own virtual thread"

chapter_end
