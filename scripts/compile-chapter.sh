#!/usr/bin/env bash
# Compilation helper for reviewed, independent chapter snapshots.
set -euo pipefail
cd "$(dirname "$0")/.."
chapter="${1:?Usage: bash scripts/compile-chapter.sh chapter01}"
[[ "$chapter" =~ ^chapter(0[1-9]|1[0-9]|2[0-6])$ ]] || { echo "Invalid chapter" >&2; exit 2; }
shopt -s nullglob
sources=("$chapter"/src/*.java)
(( ${#sources[@]} > 0 )) || { echo "No recovered Java files" >&2; exit 1; }
mkdir -p "$chapter/build"
javac --release 21 -d "$chapter/build" "${sources[@]}"
