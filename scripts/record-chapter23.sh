#!/usr/bin/env bash
# Chapter 23: two programs, StructuredServer v0.23, and the version-specific StructuredTaskScope examples:
# Preview21 on a JDK 21 (the java on PATH) and Preview25 on a JDK 25 (java on PATH, or JAVA25_HOME).
source "$(dirname "$0")/lib.sh"
chapter_begin 23
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part5-helpers.sh"
source "$REPO_ROOT/scripts/part6-helpers.sh"

cmp -s chapter23/src/RequestScope.java source/RequestScope.java || { echo "chapter23/src/RequestScope.java differs from source/" >&2; exit 1; }
cmp -s chapter23/src/StructuredServer.java source/StructuredServer.java || { echo "chapter23/src/StructuredServer.java differs from source/" >&2; exit 1; }
compile_part6_steps

echo "-- A family of tasks with no owner"
run_display orphan "java -cp out OrphanLab" java -cp "$CP" OrphanLab
observe "$TRANSCRIPTS/orphan.txt" '^get\(\) in submission order: the failure at 0\.0[0-9] s reached the parent after 2\.[0-2] s$' "waiting in submission order, a failure after ten milliseconds reaches the parent after two seconds"
observe "$TRANSCRIPTS/orphan.txt" '^get\(\) on the failing task first: the parent gives up after 0\.[01] s$' "checking the failing task first, the parent answers at once"
observe "$TRANSCRIPTS/orphan.txt" '^  the request is over; its other task is still running: true$' "and leaves the other task running"
observe "$TRANSCRIPTS/orphan.txt" '^  it ran to its end, 2\.[0-2] s after the request began, and its result was thrown away$' "which runs to its end two seconds in, for a result nobody reads"

echo "-- Step 2: RequestScope, three situations"
run_display scope "java -cp out ScopeLab" java -cp "$CP" ScopeLab
observe "$TRANSCRIPTS/scope.txt" '^both succeed \(80 and 120 ms\):  Profile \| Activity after 0\.[12] s; children still running: 0, interrupted: 0$' "both succeed: the waits overlap, and no child is left running"
observe "$TRANSCRIPTS/scope.txt" '^one fails after 10 ms:         failed: Activity service down after 0\.[01] s; children still running: 0, interrupted: 1$' "one fails: the parent knows at once, the sibling is interrupted and no child is running when fetch returns"
observe "$TRANSCRIPTS/scope.txt" '^both need 2 s, budget 300 ms:  timed out after 0\.[34] s; children still running: 0, interrupted: 2$' "both too slow: the deadline ends the block and both children are interrupted and gone"

echo "-- Step 3: StructuredServer"
P=$(free_port)
start_bg structured-server java -cp "$CP" StructuredServer "$P"; SERVER=$LAST_PID
wait_log "$TRANSCRIPTS/structured-server.txt" '^StructuredServer listening on'
run_shell structured-session "curl -s -w '   (after %{time_total} s)\n' http://127.0.0.1:$P/overview"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/structured-session.txt" '^Profile \| Activity   \(after 0\.(1[2-9]|[2-4][0-9])[0-9]* s\)$' "two calls of 80 and 120 ms, overlapped, answer /overview in a little over 120 ms"

echo "-- Step 4: the preview APIs, each on its own JDK"
if [[ -n "$JAVA21_BIN" ]]; then
  mkdir -p "$BUILD/out21"
  run_display preview21 "javac --enable-preview --release 21 -d out21 preview/java21/Preview21.java" \
    "$JAVA21_BIN/javac" --enable-preview --release 21 -d "$BUILD/out21" source/preview/java21/Preview21.java
  run_display preview21 "java --enable-preview -cp out21 Preview21" \
    "$JAVA21_BIN/java" --enable-preview -cp "$BUILD/out21" Preview21
  observe "$TRANSCRIPTS/preview21.txt" '^Profile \| Activity$' "Java 21's ShutdownOnFailure scope prints Profile | Activity"
else
  echo "-- Preview21 skipped: it needs a JDK 21 as java"
fi
if [[ -n "$JAVA25_BIN" ]]; then
  mkdir -p "$BUILD/out25"
  run_display preview25 "\$JAVA25_HOME/bin/javac --enable-preview --release 25 -d out25 preview/java25/Preview25.java" \
    "$JAVA25_BIN/javac" --enable-preview --release 25 -d "$BUILD/out25" source/preview/java25/Preview25.java
  run_display preview25 "\$JAVA25_HOME/bin/java --enable-preview -cp out25 Preview25" \
    "$JAVA25_BIN/java" --enable-preview -cp "$BUILD/out25" Preview25
  observe "$TRANSCRIPTS/preview25.txt" '^Profile \| Activity$' "Java 25's Joiner-based scope prints Profile | Activity"
  run_display preview21-on-java25 "\$JAVA25_HOME/bin/javac --enable-preview --release 25 -d out25 preview/java21/Preview21.java" \
    "$JAVA25_BIN/javac" --enable-preview --release 25 -d "$BUILD/out25" source/preview/java21/Preview21.java
  observe "$TRANSCRIPTS/preview21-on-java25.txt" 'error: cannot find symbol' "the Java 21 preview code does not compile on Java 25"
else
  echo "-- Preview25 skipped: set JAVA25_HOME to a JDK 25 to record it"
fi

chapter_end
