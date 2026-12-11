#!/usr/bin/env bash
# Compiles one chapter's listings (chapterNN/src) against the final source tree.
# Snapshot classes in chapterNN/src shadow their final versions for that chapter.
set -euo pipefail
cd "$(dirname "$0")/.."
chapter="${1:?Usage: bash scripts/compile-chapter.sh chapter01}"
[[ "$chapter" =~ ^chapter(0[1-9]|1[0-9]|2[0-6])$ ]] || { echo "Invalid chapter" >&2; exit 2; }
shopt -s nullglob
sources=("$chapter"/src/*.java)
(( ${#sources[@]} > 0 )) || { echo "$chapter: no complete listings to compile"; exit 0; }
tree="$(mktemp -d)"
trap 'rm -rf "$tree"' EXIT
javac --release 21 -d "$tree" source/*.java
rm -rf "$chapter/build"
mkdir -p "$chapter/build"
javac --release 21 -Xlint:all -cp "$tree" -d "$chapter/build" "${sources[@]}"
echo "$chapter: compiled ${#sources[@]} listing file(s)"
