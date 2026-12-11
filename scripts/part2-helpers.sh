# Helpers shared by scripts/record-chapter05.sh to record-chapter09.sh.
# Source it after lib.sh, part1-helpers.sh and chapter_begin.
#
#   build_out                    compiles source/ and then this chapter's steps against it into $OUT,
#                                as each chapter's first two commands do; fails on any javac output
#   start_server NAME CLASS ARG… starts CLASS from $OUT on a free port $P (passed as the last argument)
#                                and waits until it prints "listening"; its pid is in $SERVER
#   silent NAME                  connects a client to $P that never sends a byte (nc, stdin closed),
#                                and gives the server time to accept it; its pid is in $LAST_PID
#   java_feature                 prints the feature release of `java` (21, 25, ...)

build_out() {
  OUT="$BUILD/out"
  mkdir -p "$OUT"
  run_shell compile "javac --release 21 -Xlint:all -d $OUT source/*.java"
  run_shell compile "javac --release 21 -Xlint:all -cp $OUT -d $OUT $CHAPTER/steps/*.java"
  [[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 2 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
}

start_server() {
  local name="$1" class="$2"; shift 2
  P=$(free_port)
  start_bg "$name" java -cp "$OUT" "$class" "$@" "$P"; SERVER=$LAST_PID
  wait_log "$TRANSCRIPTS/$name.txt" 'listening'
}

silent() {
  start_bg "$1" nc 127.0.0.1 "$P" </dev/null
  sleep 0.3
}

java_feature() {
  java -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.specification\.version = //p'
}
