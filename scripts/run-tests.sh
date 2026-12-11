#!/usr/bin/env bash
# Compiles source/ and runs every test class listed in Appendix D, in order.
# Each class must exit 0 and print exactly the expected number of PASS groups.
set -euo pipefail
cd "$(dirname "$0")/.."

RELEASE="${RELEASE:-21}"
BUILD="${BUILD:-build}"
rm -rf "$BUILD"
mkdir -p "$BUILD"
javac --release "$RELEASE" -Xlint:all -Werror -d "$BUILD" source/*.java

# Test class and PASS groups, as recorded in Appendix D.
TESTS=(
  ServerTest:4 LifecycleTest:3 ConcurrentTest:4 PoolTest:4 CancellationTest:5
  AdmissionTest:6 AsyncTest:6 PublicationTest:6 CacheTest:7 LockTest:7
  LivenessTest:5 PerformanceTest:3 ConcurrencyTestingLab:5 NioTest:4
  ReactorTest:2 AioTest:4 VirtualServerTest:3 StructuredTest:4 ContextTest:4
)

total=0
failed=()
for entry in "${TESTS[@]}"; do
  cls="${entry%%:*}"
  want="${entry##*:}"
  echo "== $cls"
  log="$(mktemp)"
  if timeout 120 java -cp "$BUILD" "$cls" 2>&1 | tee "$log"; [[ "${PIPESTATUS[0]}" -eq 0 ]]; then
    got=$(grep -c '^PASS ' "$log" || true)
    if [[ "$got" -ne "$want" ]]; then
      echo "FAIL $cls printed $got PASS groups, expected $want"
      failed+=("$cls")
    fi
    total=$((total + got))
  else
    echo "FAIL $cls exited with an error"
    failed+=("$cls")
  fi
  rm -f "$log"
done

echo
echo "PASS groups: $total (Appendix D: 86) across ${#TESTS[@]} test classes"
if (( ${#failed[@]} > 0 )); then
  echo "Failed: ${failed[*]}"
  exit 1
fi
