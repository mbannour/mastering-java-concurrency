#!/usr/bin/env bash
# Chapter 6: four programs, from ThreadPoolExecutor's rules to PoolServer (v0.6).
source "$(dirname "$0")/lib.sh"
chapter_begin 06
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part2-helpers.sh"
build_out

# silent_crowd NAME N   connects N silent clients at once; their pids are in CROWD
silent_crowd() {
  local i
  CROWD=()
  for i in $(seq 1 "$2"); do
    start_bg "$1-$i" nc 127.0.0.1 "$P" </dev/null
    CROWD+=("$LAST_PID")
  done
  sleep 0.5
}

echo "-- Step 1: what is a task, if it is not a thread?"
run_shell pool-lab "java -cp $OUT PoolLab"
F="$TRANSCRIPTS/pool-lab.txt"
observe_count "$F" '^task [12]: started a new worker   \(workers [12], queued 0\)$' 2 "tasks 1 and 2 each start a worker"
observe_count "$F" '^task [345]: queued   \(workers 2, queued [123]\)$' 3 "tasks 3, 4 and 5 are queued"
observe "$F" '^task 6: started a new worker   \(workers 3, queued 3\)$' "task 6 starts a worker while task 3 is still queued: the pool is not FIFO"
observe "$F" '^task 7: started a new worker   \(workers 4, queued 3\)$' "task 7 starts the fourth and last worker"
observe "$F" '^task 8: REJECTED$' "task 8 is rejected"
observe_count "$F" '^   task [1-7] ran on pool-1-thread-[1-4]$' 7 "all seven admitted tasks run on the four workers once released"
observe "$F" "^a Callable's result, through its Future: 42$" "a Callable's value arrives through Future.get"
observe "$F" "^a task's exception, through its Future: java\.lang\.IllegalStateException: inside the task$" "and so does its exception"

echo "-- Step 2: what if the line has no end?"
start_server fixed-pool-server Step2FixedPool
silent_crowd fixed-pool-silent 16
run_shell fixed-pool "curl -sS -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/health"
stop_bg "$SERVER"
for pid in "${CROWD[@]}"; do stop_bg "$pid"; done
rm -f "$TRANSCRIPTS"/fixed-pool-silent-*.txt
observe "$TRANSCRIPTS/fixed-pool-server.txt" '^accepted 16: 4 being served, 12 open sockets waiting$' "four connections served, twelve accepted sockets waiting in the queue"
observe "$TRANSCRIPTS/fixed-pool.txt" '^UP   \(after ([7-9]\.[0-9]*|6\.[5-9][0-9]*) s\)$' "nobody is refused, and the health check is answered about eight seconds later"

echo "-- Step 3: PoolServer with two workers and two queue slots"
start_server pool-server RunPool 2 2
silent_crowd pool-silent 4
run_shell pool "curl -sS http://127.0.0.1:$P/health   # two workers busy, two sockets queued"
for pid in "${CROWD[@]}"; do wait_exit "$pid"; done
run_shell pool "curl -sS -w '\n' http://127.0.0.1:$P/stats"
stop_bg "$SERVER"
rm -f "$TRANSCRIPTS"/pool-silent-*.txt
observe "$TRANSCRIPTS/pool.txt" '^curl: \((52|56)\) (Empty reply from server|Recv failure: Connection reset by peer)$' "the fifth connection is refused at once"
observe "$TRANSCRIPTS/pool.txt" '^owned=1 queued=0 rejected=1$' "the server counted the refusal and owns only the /stats connection"

echo "-- Break it: the tasks that never ran"
run_shell shutdown-lab "java -cp $OUT ShutdownLab"
F="$TRANSCRIPTS/shutdown-lab.txt"
observe "$F" '^three tasks submitted: 1 running, 2 queued, 3 resources open$' "one task runs, two wait, three resources are open"
observe "$F" '^after shutdownNow\(\): 2 tasks handed back, 2 resources still open$' "shutdownNow hands back the two queued tasks, whose finally blocks never ran"
observe "$F" '^after releasing the tasks that never ran: 0 resources open$' "releasing them by hand closes everything"

chapter_end
