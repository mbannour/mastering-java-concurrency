#!/usr/bin/env bash
# Chapter 26: two programs and the five servers. Each server runs alone in its own JVM on a free port:
# HealthLoad measures it, then IdleClients holds 100 silent connections while one health check is timed and
# the JVM's platform threads are counted. Timings vary; only the shapes the text relies on are checked.
source "$(dirname "$0")/lib.sh"
chapter_begin 26
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"
source "$REPO_ROOT/scripts/part6-helpers.sh"

cmp -s chapter26/steps/IdleClients.java chapter19/steps/IdleClients.java || { echo "IdleClients.java differs from chapter19/steps/" >&2; exit 1; }
compile_part6_steps

# The platform pool is LoomServer's DeadlineServer (Appendix G main) with eight workers and room in its queue
# for all hundred silent clients and the health check. Its queue deadline is two seconds, so a health check
# queued longer than that would be closed unanswered: the silent clients are therefore held for 1 s.
HOLD=1.0
SERVERS=(
  "platform pool|LoomServer|8 128"
  "selector|NioServer|"
  "reactor|ReactorServer|"
  "completion|AioServer|"
  "virtual threads|VirtualServer|"
)

{ echo "\$ # for each server, in its own JVM:  java -cp out <Server> <port> &  java -cp out HealthLoad <label> <port>"
  java -cp "$CP" HealthLoad --header; } | tee "$TRANSCRIPTS/comparison.txt"
{ echo "\$ # for each server:  java -cp out IdleClients 100 <port> &  then  curl http://127.0.0.1:<port>/health  and  jcmd <pid> Thread.print | grep -c '^\"'"
  echo "100 silent connections held open for $HOLD s, then released; one health check meanwhile"
  printf '%-18s%-24s%s\n' "server" "health check answered" "platform threads in the JVM"; } | tee "$TRANSCRIPTS/idle.txt"

for entry in "${SERVERS[@]}"; do
  IFS='|' read -r label class extra <<<"$entry"
  echo "-- $label: $class"
  P=$(free_port)
  # shellcheck disable=SC2086
  start_quiet "server-$class" java -cp "$CP" "$class" "$P" $extra; SERVER=$LAST_PID
  wait_port "$P"
  java -cp "$CP" HealthLoad "$label" "$P" 2>&1 | tee -a "$TRANSCRIPTS/comparison.txt"

  start_quiet "idle-$class" java -cp "$CP" IdleClients 100 "$P"; CLIENTS=$LAST_PID
  wait_log "$BUILD/idle-$class.log" '^opened 100 silent connections'
  health="$BUILD/health-$class.txt"
  curl -s -o /dev/null -w '%{http_code} after %{time_total} s\n' "http://127.0.0.1:$P/health" >"$health" 2>&1 &
  CURL=$!
  { "$JCMD" "$SERVER" Thread.print | grep -c '^"' || true; } >"$BUILD/threads-$class.txt" &
  JCMD_PID=$!
  sleep "$HOLD"
  stop_bg "$CLIENTS"
  wait "$CURL" "$JCMD_PID" || true
  threads=$(cat "$BUILD/threads-$class.txt")
  printf '%-18s%-24s%s\n' "$label" "$(eval "$ROUND_TIMES" <"$health")" "$threads" | tee -a "$TRANSCRIPTS/idle.txt"
  stop_bg "$SERVER"
done

observe "$TRANSCRIPTS/comparison.txt" '^16 clients x 50 requests, three trials$' "HealthLoad runs 16 clients of 50 requests, three trials, against each server"
for label in "platform pool" "selector" "reactor" "completion" "virtual threads"; do
  observe "$TRANSCRIPTS/comparison.txt" "^$label +[1-9][0-9]* +[1-9][0-9]* +[1-9][0-9]* +[0-9]+\.[0-9] +0$" "$label: every request answered with 200 UP, none failed, lowest, median and highest goodput reported"
done
observe "$TRANSCRIPTS/idle.txt" '^platform pool +200 after (0\.9|1\.[0-6]) s +[0-9]{1,3}$' "the pool's health check waits for the silent clients to leave (about their $HOLD s hold)"
for label in "selector" "reactor" "completion" "virtual threads"; do
  observe "$TRANSCRIPTS/idle.txt" "^$label +200 after 0\.[0-3] s +[0-9]{1,2}\$" "$label answers the health check at once while the silent clients wait, with a few tens of platform threads"
done

chapter_end
