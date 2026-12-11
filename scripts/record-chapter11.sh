#!/usr/bin/env bash
# Chapter 11: three programs (MixedConfigLab, EscapeLab, ThreadLocalLab) and LoomServer v0.11.
source "$(dirname "$0")/lib.sh"
chapter_begin 11
source "$REPO_ROOT/scripts/part1-helpers.sh"
source "$REPO_ROOT/scripts/part3-helpers.sh"

compile_chapter_steps
observe_count "$TRANSCRIPTS/compile.txt" '.' 2 "source/ and the three programs compile with -Xlint:all and no warnings"

echo "-- Two volatile fields, or one reference?"
run_lab mixed-config-lab MixedConfigLab
observe "$TRANSCRIPTS/mixed-config-lab.txt" '^two volatile fields: +[1-9][0-9]* of 1000000 readings mixed two editions$' \
  "two volatile fields: readers see editions that were never published"
observe "$TRANSCRIPTS/mixed-config-lab.txt" '^one snapshot reference: 0 mixed, 0 went back to an older version$' \
  "one snapshot reference: no mixture and no step back"
observe "$TRANSCRIPTS/mixed-config-lab.txt" '^a late publisher offers version ([0-9]+) when the current is [0-9]+: accepted = false$' \
  "a stale publisher is refused by the version check"

echo "-- Step 2: when is an object safe to hand over?"
run_lab escape-lab EscapeLab
observe "$TRANSCRIPTS/escape-lab.txt" '^a listener called from the constructor read the final field limit = 0$' \
  "constructor escape: the final field is read before it is assigned"
observe "$TRANSCRIPTS/escape-lab.txt" '^after the constructor returned, limit = 64$' \
  "after construction the field holds its value"
observe "$TRANSCRIPTS/escape-lab.txt" "^record holding the caller's set, after the caller adds to it: \[experimental, search\]$" \
  "a final component holding the caller's set still changes"
observe "$TRANSCRIPTS/escape-lab.txt" '^record holding Set\.copyOf: +\[search\]$' \
  "Set.copyOf keeps the caller's later change out"

echo "-- Step 3: state that is not shared at all"
run_lab thread-local-lab ThreadLocalLab
observe "$TRANSCRIPTS/thread-local-lab.txt" '^no cleanup: +the next request on that worker sees user = alice$' \
  "without cleanup the next request on the pooled worker sees alice"
observe "$TRANSCRIPTS/thread-local-lab.txt" '^with finally: the next request on that worker sees user = null$' \
  "with finally the worker is clean"
observe "$TRANSCRIPTS/thread-local-lab.txt" '^set on the submitting thread, read inside a pool task: +user = null$' \
  "a ThreadLocal does not follow work to another thread"

echo "-- The server"
start_loomserver v011-server
run_shell v011-requests "curl -s -w '\n' http://127.0.0.1:$P/config"
stop_bg "$SERVER"
observe "$TRANSCRIPTS/v011-requests.txt" '^1:LoomServer:false:reports,search$' \
  "/config describes the one snapshot the handler captured"

chapter_end
