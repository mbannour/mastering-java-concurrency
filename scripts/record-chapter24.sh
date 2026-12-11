#!/usr/bin/env bash
# Chapter 24: one program, ContextServer v0.24, and the version-specific scoped-value examples:
# Context21 on a JDK 21 with previews (the java on PATH) and ScopedStable25 on a JDK 25 (java on PATH, or JAVA25_HOME).
source "$(dirname "$0")/lib.sh"
chapter_begin 24
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"
source "$REPO_ROOT/scripts/part6-helpers.sh"

cmp -s chapter24/src/ContextServer.java source/ContextServer.java || { echo "chapter24/src/ContextServer.java differs from source/" >&2; exit 1; }
compile_part6_steps

echo "-- The context that went missing"
run_display lostcontext "java -cp out LostContextLab" java -cp "$CP" LostContextLab
observe "$TRANSCRIPTS/lostcontext.txt" "^ThreadLocal, child on its own thread:                    request B's child sees null$" "a ThreadLocal belongs to a thread: the child on another thread sees null"
observe "$TRANSCRIPTS/lostcontext.txt" "^InheritableThreadLocal, a new thread per task:           request B's child sees B$" "an InheritableThreadLocal copied into a new thread per task is right"
observe "$TRANSCRIPTS/lostcontext.txt" "^InheritableThreadLocal, a pooled worker from request A:  request B's child sees A$" "a pooled worker created during request A makes request B's child see A"
observe "$TRANSCRIPTS/lostcontext.txt" "^passed as an argument, same pooled worker:               request B's child sees B$" "passed as an argument, the value is right on the same pooled worker"

echo "-- Step 1: ContextServer, one context per request"
P=$(free_port)
start_bg context-server java -cp "$CP" ContextServer "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/context-server.txt" '^ContextServer listening on'
run_shell context-session "curl -s http://127.0.0.1:$P/context; echo"
run_shell context-session "curl -s http://127.0.0.1:$P/context; echo"
stop_bg "$SERVER"
grep -E '^[0-9a-f-]{36} \| ' "$TRANSCRIPTS/context-session.txt" \
  | awk '{ n++; if (!($1 in seen)) { seen[$1] = 1; d++ } } END { printf "(requests: %d, distinct ids: %d)\n", n, d }' \
  | tee -a "$TRANSCRIPTS/context-session.txt"
observe_count "$TRANSCRIPTS/context-session.txt" '^([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}) \| profile:\1 \| activity:\1$' 2 "within each response the three ids agree"
observe "$TRANSCRIPTS/context-session.txt" '^\(requests: 2, distinct ids: 2\)$' "between responses they differ"

echo "-- Steps 3 and 4: scoped values, each on its own JDK"
if [[ -n "$JAVA21_BIN" ]]; then
  mkdir -p "$BUILD/out21"
  run_display context21 "javac --enable-preview --release 21 -d out21 preview/java21/Context21.java" \
    "$JAVA21_BIN/javac" --enable-preview --release 21 -d "$BUILD/out21" source/preview/java21/Context21.java
  run_display context21 "java --enable-preview -cp out21 Context21" \
    "$JAVA21_BIN/java" --enable-preview -cp "$BUILD/out21" Context21
  observe "$TRANSCRIPTS/context21.txt" '^PASS ScopedValue nesting, exceptional restoration, structured inheritance, ordinary-thread isolation$' "Context21 asserts nesting, exceptional restoration, structured inheritance and ordinary-thread isolation on Java 21"
else
  echo "-- Context21 skipped: it needs a JDK 21 as java"
fi
if [[ -n "$JAVA25_BIN" ]]; then
  mkdir -p "$BUILD/out25"
  run_display scopedstable25 "\$JAVA25_HOME/bin/javac --release 25 -d out25 preview/java25/ScopedStable25.java" \
    "$JAVA25_BIN/javac" --release 25 -d "$BUILD/out25" source/preview/java25/ScopedStable25.java
  run_display scopedstable25 "\$JAVA25_HOME/bin/java -cp out25 ScopedStable25" \
    "$JAVA25_BIN/java" -cp "$BUILD/out25" ScopedStable25
  observe "$TRANSCRIPTS/scopedstable25.txt" '^request-A$' "on Java 25 ScopedValue is final and runs without a preview flag"
else
  echo "-- ScopedStable25 skipped: set JAVA25_HOME to a JDK 25 to record it"
fi

chapter_end
