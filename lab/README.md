# LoomLab — reproducible concurrency laboratory

Run the book's existing experiments in a Linux container without modifying the
published recordings. Requires Docker Engine or Docker Desktop with Compose v2.
No ports are published; networking is disabled except for container loopback.

## Quick start (Bash, WSL or Git Bash)

From the repository root:

```bash
mkdir -p results
export SOURCE_REVISION=$(git rev-parse HEAD)
export JAVA_VERSION=21 LAB_CPUS=2 LAB_MEMORY=2g
docker compose build
docker compose run --rm lab env
docker compose run --rm lab smoke
docker compose run --rm lab tests --timeout 1200
docker compose run --rm lab chapter 16 --repeat 3
docker compose run --rm lab chapter 22 --repeat 3
docker compose run --rm lab chapter 26 --repeat 3
```

Change JAVA_VERSION to 25 and rebuild for Java 25. Each container runs one JDK;
run both separately. Java 25-only branches of the existing scripts may differ
from a dual-JDK recording. Run all chapters with
`docker compose run --rm lab all --timeout 300`. This can take substantial time.
Failures are retained and return a nonzero exit code.

| Profile | LAB_CPUS | LAB_MEMORY |
|---|---:|---|
| Minimal | 1 | 512m |
| Small (default) | 2 | 2g |
| Standard | 4 | 4g |
| Advanced | 8 | 8g |

Minimal is for exploring failure, not a guarantee all tests complete.
Chapter 22 creates 2,000 platform threads and 100,000 virtual threads;
native memory, host task limits and Docker Desktop VM limits may prevent it.
Increase LAB_PIDS if appropriate; do not hide failures. The default is 8192.
CPU quota is not physical-core reservation. On Linux, optional CPU affinity can
be set via docker run --cpuset-cpus with valid host CPU IDs. Docker Desktop
uses a Linux VM; its allocated resources must exceed the intended limits.

## Evidence

Each invocation creates a timestamped results directory with environment.json,
console.log, summary.json, resources.csv, and newly generated chapter transcripts
and verification reports. Each trial runs in a fresh temporary copy. Existing
chapter recordings are removed from the copy before replay to avoid presenting
stale evidence as new. Results are not committed by default.

Resource sampling uses cgroup v2 every 250 ms. CPU counters are cumulative
microseconds, memory is bytes, pids counts tasks (including platform threads),
not virtual threads. Blank values indicate unavailable metrics. Samples include
the client, JVM, shell and collector; they are not server-only measurements.
Memory peak is container-wide and may include prior trials. Elapsed time in
summary.json includes script compilation and setup, not HTTP latency. Read the
chapter's raw output for its actual measurement boundaries.

For image provenance, record the image ID and host details explicitly:
```bash
docker compose run --rm \
  -e LOOMLAB_IMAGE_ID="$(docker image inspect loomlab:$JAVA_VERSION --format '{{.Id}}')" \
  -e LOOMLAB_HOST="$(uname -a)" lab chapter 26
```

Base images currently use version tags; for a frozen release pin reviewed
multi-architecture image digests and dependency versions. The Git revision
argument identifies the checked-out commit, not uncommitted changes. Build from
a clean checkout for release evidence. No identical-performance guarantee:
host CPU, scheduling, throttling, JIT, GC and virtualization differ. Compare
multiple trials, inspect failures, and use identical workloads. Existing chapter
scripts include timing-based checks that may fail on constrained machines.

This baseline does not claim JMH, JCStress, JFR or Grafana integration, nor a
dedicated server/load-generator benchmark. Those are follow-up enhancements.
