# Helpers shared by scripts/record-chapter22.sh to record-chapter24.sh.
# Source it after lib.sh, part1-helpers.sh, part5-helpers.sh and chapter_begin.
#
#   JAVA_FEATURE                   the feature release of the java on PATH (21, 25, ...)
#   JAVA21_BIN, JAVA25_BIN         directory of a JDK 21 / JDK 25 bin/, or empty when none is available:
#                                  the java on PATH if it is that release, else $JAVA25_HOME for JDK 25
#   run_display NAME 'SHOWN' CMD.. appends "$ SHOWN" and the output of CMD to NAME.txt (the command is shown
#                                  as the book prints it, without this machine's paths)
#   compile_part6_steps            compiles source/ and the chapter's steps against it (see below)
#   start_quiet NAME CMD...        starts a background program whose output stays out of the transcripts (see below)
#   pinning_expectation FILE       prints the synchronized time the chapter predicts for the release that FILE's
#                                  PinningLab ran on: 2.0 before Java 24, 0.5 from Java 24 on (JEP 491)

JAVA_FEATURE="$(java -XshowSettings:properties -version 2>&1 | sed -nE 's/^ *java\.specification\.version = ([0-9]+).*/\1/p')"
_java_bin="$(dirname "$(readlink -f "$(command -v java)")")"
JAVA21_BIN=""
JAVA25_BIN=""
[[ "$JAVA_FEATURE" == 21 ]] && JAVA21_BIN="$_java_bin"
if [[ "$JAVA_FEATURE" == 25 ]]; then
  JAVA25_BIN="$_java_bin"
elif [[ -n "${JAVA25_HOME:-}" && -x "$JAVA25_HOME/bin/java" ]]; then
  JAVA25_BIN="$JAVA25_HOME/bin"
fi

run_display() {
  local name="$1" shown="$2"; shift 2
  { echo "\$ $shown"; "$@" 2>&1 || echo "(exit status $?)"; } | tee -a "$TRANSCRIPTS/$name.txt"
}

pinning_expectation() {
  local release
  release=$(sed -nE 's/^Java ([0-9]+), .*/\1/p' "$1")
  if [[ -n "$release" && "$release" -ge 24 ]]; then echo 0.5; else echo 2.0; fi
}

# compile_part6_steps   compiles source/ and then chapterNN/steps/*.java against it, as the chapter does;
#                       the transcript shows the chapter's command rather than this machine's build paths.
compile_part6_steps() {
  compile_source_tree
  mkdir -p "$BUILD/steps"
  run_display compile "javac --release 21 -Xlint:all -cp out -d out $CHAPTER/steps/*.java" \
    javac "${JAVAC_FLAGS[@]}" -cp "$BUILD/source" -d "$BUILD/steps" "$CHAPTER"/steps/*.java
  [[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
  CP="$BUILD/steps:$BUILD/source"
}

# start_quiet NAME CMD...   like start_bg, but the program's output goes to $BUILD/NAME.log, not to a transcript
#                           (for servers whose output the chapter does not print). Sets LAST_PID; stopped on exit.
start_quiet() {
  local name="$1"; shift
  "$@" >"$BUILD/$name.log" 2>&1 &
  _bg_pids+=("$!")
  LAST_PID=$!
}
