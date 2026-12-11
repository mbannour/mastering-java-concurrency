# Helpers shared by scripts/record-chapter10.sh to record-chapter14.sh.
# Source it after lib.sh, part1-helpers.sh and chapter_begin.
#
#   compile_chapter_steps          compiles source/ into $BUILD/out, then chapterNN/steps/*.java against it
#                                  (the book's `javac -d out source/*.java; javac -cp out -d out ...`)
#   start_loomserver NAME          starts the server the chapter calls `java -cp out LoomServer` on a free
#                                  port P, logging to NAME.txt, and waits until it is listening
#   run_lab NAME CLASS             runs one step program and records `$ java -cp out CLASS` and its output

OUT=""

compile_chapter_steps() {
  OUT="$BUILD/out"
  mkdir -p "$OUT"
  local log="$TRANSCRIPTS/compile.txt"
  {
    echo "\$ javac --release 21 -Xlint:all -d out source/*.java"
    echo "\$ javac --release 21 -Xlint:all -cp out -d out $CHAPTER/steps/*.java"
  } >"$log"
  if ! javac "${JAVAC_FLAGS[@]}" -d "$OUT" "$REPO_ROOT"/source/*.java >>"$log" 2>&1 \
      || ! javac "${JAVAC_FLAGS[@]}" -cp "$OUT" -d "$OUT" "$STEPS"/*.java >>"$log" 2>&1; then
    cat "$log" >&2
    echo "compilation failed" >&2
    exit 1
  fi
  cat "$log"
}

# Until ResourceRoutes (Appendix G) is part of source/, LoomServer.main serves only the Chapter 4 routes;
# the Part III routes are then served by scripts/harness/Part3Server.java over the same classes.
start_loomserver() {
  local name="$1"
  P=$(free_port)
  if [[ -f "$OUT/ResourceRoutes.class" ]]; then
    start_bg "$name" java -cp "$OUT" LoomServer "$P"
  else
    mkdir -p "$BUILD/harness"
    javac --release 21 -Xlint:all -Werror -cp "$OUT" -d "$BUILD/harness" "$REPO_ROOT/scripts/harness/Part3Server.java"
    start_bg "$name" java -cp "$OUT:$BUILD/harness" Part3Server "$P"
  fi
  SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$name.txt" 'listening on port'
}

run_lab() {
  local name="$1" class="$2"
  { echo "\$ java -cp out $class"; java -cp "$OUT" "$class" 2>&1 || echo "(exit status $?)"; } | tee "$TRANSCRIPTS/$name.txt"
}
