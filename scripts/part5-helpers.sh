# Helpers shared by scripts/record-chapter19.sh to record-chapter21.sh.
# Source it after lib.sh, part1-helpers.sh and chapter_begin.
#
#   compile_part5_steps            compiles source/ and then chapterNN/steps/*.java against it, as the chapter does
#   ROUND_TIMES                    a perl filter that rounds "after 1.234567 s" to "after 1.2 s" (the book's tenths)
#   JCMD                           the jcmd next to the java on PATH, so JDK 21 and JDK 25 recordings both work
#   count_threads NAME PID [REGEX] appends "$ jcmd <pid> Thread.print | grep -c '^\"REGEX'" and its count to NAME.txt

ROUND_TIMES="perl -pe 's/after ([0-9]+\\.[0-9]+) s/sprintf(\"after %.1f s\", \$1)/ge'"
JCMD="$(dirname "$(readlink -f "$(command -v java)")")/jcmd"

compile_part5_steps() {
  compile_source_tree
  run_shell compile "javac --release 21 -Xlint:all -cp $BUILD/source -d $BUILD/steps $CHAPTER/steps/*.java"
  [[ $(wc -l <"$TRANSCRIPTS/compile.txt") -eq 1 ]] || { echo "javac printed warnings or errors" >&2; exit 1; }
  CP="$BUILD/steps:$BUILD/source"
}

count_threads() {
  local name="$1" pid="$2" prefix="${3:-}" count
  count=$("$JCMD" "$pid" Thread.print | grep -c "^\"$prefix" || true)
  { echo "\$ jcmd <pid> Thread.print | grep -c '^\"$prefix'"; echo "$count"; } | tee -a "$TRANSCRIPTS/$name.txt"
}
