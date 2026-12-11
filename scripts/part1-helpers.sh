# Helpers shared by scripts/record-chapter01.sh to record-chapter04.sh.
# Source it after lib.sh and chapter_begin.
#
#   run_shell NAME 'COMMAND'       runs a shell pipeline, appends "$ COMMAND" and its output to NAME.txt
#   wait_log FILE REGEX            waits until a background program has printed REGEX (it never connects)
#   wait_exit PID [SECONDS]        waits for a program that ends by itself; kills it if it overruns
#   mask_client_ports FILE         replaces client port numbers at the start of server log lines with PORT
#   with_port FILE PORT OUTDIR     copies a step that listens on 8080 into OUTDIR, listening on PORT
#   observe_count FILE REGEX N "w" like observe, but REGEX must match exactly N lines

run_shell() {
  local name="$1" cmd="$2"
  { echo "\$ $cmd"; bash -c "$cmd" 2>&1 || true; } | tee -a "$TRANSCRIPTS/$name.txt"
}

wait_log() {
  local file="$1" regex="$2" i
  for i in $(seq 1 200); do
    if grep -Eq -- "$regex" "$file" 2>/dev/null; then return 0; fi
    sleep 0.05
  done
  echo "never printed /$regex/ in $file" >&2
  return 1
}

wait_exit() {
  local pid="$1" seconds="${2:-10}" i
  for i in $(seq 1 $((seconds * 20))); do
    if ! kill -0 "$pid" 2>/dev/null; then wait "$pid" 2>/dev/null || true; return 0; fi
    sleep 0.05
  done
  echo "process $pid did not end within $seconds s" >&2
  stop_bg "$pid"
  return 1
}

mask_client_ports() {
  sed -i -E 's#^(  )?/127\.0\.0\.1:[0-9]+  #\1/127.0.0.1:PORT  #' "$1"
}

with_port() {
  local file="$1" port="$2" out="$3"
  mkdir -p "$out"
  sed "s/8080/$port/g" "$file" >"$out/$(basename "$file")"
}

# observe_count FILE REGEX N "wording"   like observe, but REGEX must match exactly N lines.
observe_count() {
  local file="$1" regex="$2" n="$3" wording="$4" found
  found=$(grep -Ec -- "$regex" "$file" 2>/dev/null || true)
  if [[ "$found" -eq "$n" ]]; then
    observe "$file" "$regex" "$wording"
  else
    echo "expected $n lines matching /$regex/ in $file, found $found" >&2
    observe "$file" '$.^' "$wording"
  fi
}
