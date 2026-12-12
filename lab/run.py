#!/usr/bin/env python3
"""Run book experiments in an isolated workspace; retain observations even on failure."""
import argparse
import csv
import datetime as dt
import json
import os
from pathlib import Path
import platform
import shutil
import signal
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
CG = Path("/sys/fs/cgroup")
CG_FILES = ("cpu.max", "cpu.stat", "cpuset.cpus.effective", "memory.max",
            "memory.current", "memory.peak", "memory.events", "memory.swap.max",
            "pids.max", "pids.current", "pids.events")
def read(path):
    try:
        return path.read_text().strip()
    except OSError:
        return None

def cgroup():
    return {name: read(CG / name) for name in CG_FILES}

def command_output(cmd):
    p = subprocess.run(cmd, text=True, stdout=subprocess.PIPE,
                       stderr=subprocess.STDOUT, check=False)
    return {"exit_code": p.returncode, "output": p.stdout}

def environment():
    return {"utc": dt.datetime.now(dt.timezone.utc).isoformat(),
            "revision": os.getenv("LOOMLAB_REVISION", "unknown"),
            "image_id": os.getenv("LOOMLAB_IMAGE_ID", "unknown"),
            "host_description": os.getenv("LOOMLAB_HOST", "not supplied"),
            "platform": platform.platform(), "architecture": platform.machine(),
            "cpu_model": next((line.split(":", 1)[1].strip()
                              for line in (read(Path("/proc/cpuinfo")) or "").splitlines()
                              if line.startswith("model name") and ":" in line), None),
            "affinity": sorted(os.sched_getaffinity(0)) if hasattr(os, "sched_getaffinity") else None,
            "java": command_output(["java", "-version"]),
            "jvm": command_output(["java", str(ROOT / "lab/Environment.java")]),
            "cgroup_v2": cgroup(), "java_tool_options": os.getenv("JAVA_TOOL_OPTIONS")}

def number(name):
    value = read(CG / name)
    try:
        return int(value)
    except (ValueError, TypeError):
        return None

def cpu_stat():
    result = {}
    for line in (read(CG / "cpu.stat") or "").splitlines():
        key, value = line.split()
        result[key] = int(value)
    return result

def run_one(work, output, cmd, chapters, timeout):
    output.mkdir(parents=True, exist_ok=False)
    before = cgroup()
    start = time.monotonic()
    with (output / "console.log").open("w") as log, (output / "resources.csv").open("w", newline="") as raw:
        writer = csv.writer(raw)
        writer.writerow(["elapsed_s", "cpu_usage_usec", "throttled_usec", "nr_throttled",
                         "memory_bytes", "pids"])
        p = subprocess.Popen(cmd, cwd=work, stdout=log, stderr=subprocess.STDOUT,
                             start_new_session=True)
        timed_out = False
        try:
            while True:
                stats = cpu_stat()
                elapsed = time.monotonic() - start
                writer.writerow([round(elapsed, 6), stats.get("usage_usec"),
                                 stats.get("throttled_usec"), stats.get("nr_throttled"),
                                 number("memory.current"), number("pids.current")])
                raw.flush()
                if p.poll() is not None:
                    break
                if elapsed >= timeout:
                    timed_out = True
                    break
                time.sleep(0.25)
        finally:
            # Remove background servers even when a recording script fails.
            try:
                os.killpg(p.pid, signal.SIGTERM)
            except ProcessLookupError:
                pass
            try:
                p.wait(timeout=5)
            except subprocess.TimeoutExpired:
                os.killpg(p.pid, signal.SIGKILL)
                p.wait()
    for chapter in chapters:
        steps = work / f"chapter{chapter}" / "steps"
        dest = output / f"chapter{chapter}"
        dest.mkdir(exist_ok=True)
        for name in ("transcripts", "VERIFICATION.md"):
            path = steps / name
            if path.is_dir():
                shutil.copytree(path, dest / name)
            elif path.is_file():
                shutil.copy2(path, dest / name)
    summary = {"command": cmd, "exit_code": 124 if timed_out else p.returncode,
               "elapsed_seconds": time.monotonic() - start, "timed_out": timed_out,
               "cgroup_before": before, "cgroup_after": cgroup()}
    (output / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(f"{output.name}: exit={summary['exit_code']} elapsed={summary['elapsed_seconds']:.2f}s", flush=True)
    return summary["exit_code"]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=["env", "smoke", "tests", "chapter", "all"])
    parser.add_argument("chapter", nargs="?", type=int, choices=range(1, 27), metavar="N")
    parser.add_argument("--repeat", type=int, default=1)
    parser.add_argument("--timeout", type=int, default=300, help="seconds per command")
    parser.add_argument("--output", type=Path, default=Path("/results"))
    args = parser.parse_args()
    if (args.mode == "chapter") != (args.chapter is not None):
        parser.error("chapter mode requires a chapter number; other modes do not")
    if args.repeat < 1 or args.timeout < 1:
        parser.error("repeat and timeout must be positive")
    stamp = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%dT%H%M%S.%fZ")
    output = args.output.resolve() / stamp
    output.mkdir(parents=True, exist_ok=False)
    env = environment()
    (output / "environment.json").write_text(json.dumps(env, indent=2) + "\n")
    print(json.dumps(env, indent=2), flush=True)
    if env["jvm"]["exit_code"] or env["java"]["exit_code"]:
        return 1
    if args.mode == "env":
        return 0
    if args.mode == "smoke":
        jobs = [("smoke", ["bash", "-c", "mkdir -p out && javac --release 21 -Xlint:all -Werror -d out source/*.java"], [])]
    elif args.mode == "tests":
        jobs = [("tests", ["bash", "scripts/run-tests.sh"], [])]
    else:
        chapters = [args.chapter] if args.mode == "chapter" else range(1, 27)
        jobs = [(f"chapter{n:02}", ["bash", f"scripts/record-chapter{n:02}.sh"], [f"{n:02}"]) for n in chapters]
    failed = False
    for trial in range(1, args.repeat + 1):
        for label, cmd, chapters in jobs:
            with tempfile.TemporaryDirectory(prefix="loomlab-") as tmp:
                work = Path(tmp) / "repo"
                shutil.copytree(ROOT, work, ignore=shutil.ignore_patterns(
                    ".git", "results", "build", "out", "out-ci", "target", "__pycache__"))
                for chapter in chapters:
                    steps = work / f"chapter{chapter}" / "steps"
                    shutil.rmtree(steps / "transcripts", ignore_errors=True)
                    (steps / "VERIFICATION.md").unlink(missing_ok=True)
                rc = run_one(work, output / f"trial-{trial:02}-{label}", cmd, chapters, args.timeout)
                failed |= rc != 0
    print(f"Results: {output}", flush=True)
    return int(failed)

if __name__ == "__main__":
    raise SystemExit(main())
