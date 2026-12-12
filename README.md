# Mastering Java Concurrency by Building Your Own Web Server

Companion repository for Mohamed Ali Bannour's book, covering LoomServer v1.0, Java 21 and Java 25.

## Status: rebuilt from the 446-page revised edition

[![Java 21 and 25 CI](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/java-ci.yml/badge.svg)](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/java-ci.yml)

This repository is the book's companion, rebuilt from the revised edition itself. The original source archive was not
available. Printed listings are reproduced verbatim at the line numbers the book gives; classes and programs that the
book describes but does not print were written for this edition and are marked "Author review required".
[docs/SOURCE_CHANGES.md](docs/SOURCE_CHANGES.md) lists every source file with its purpose and provenance, and each
chapter README records its own deviations.

| | Appendix D | This repository |
|---|---|---|
| Intermediate programs (`chapterNN/steps/*.java`) | 115 | 115 |
| Regression PASS groups (`scripts/run-tests.sh`), Java 21 and 25 | 86 | 86 |
| Transcripts (`chapterNN/steps/transcripts/`) | 162 | 223 |
| Checked observations (`chapterNN/steps/VERIFICATION.md`) | 337 | 424 |

## Layout

- `source/`: the final version of every class, in one default-package tree. It compiles with
  `javac --release 21 -Xlint:all -Werror` on JDK 21 and 25, and with `--release 25` on JDK 25.
- `source/preview/java21`, `source/preview/java25`: the version-specific StructuredTaskScope and ScopedValue examples.
- `source/jcstress-lab`: the JCStress examples of Chapter 17. They need the JCStress harness and are not compiled.
- `chapterNN/`: each chapter's README, `listings.md`, complete listings in `src/`, and in `steps/` the intermediate
  programs, transcripts and `VERIFICATION.md`.
- `scripts/`: `run-tests.sh` (the 19 regression classes), `record-chapterNN.sh` (replays a chapter and checks its
  observations) and `compile-chapter.sh`.

## Running

```bash
javac -d out source/*.java                 # the final tree
bash scripts/run-tests.sh                  # 86 PASS groups
bash scripts/record-chapter07.sh           # replay one chapter; writes chapter07/steps/VERIFICATION.md
bash scripts/compile-chapter.sh chapter04  # compile a chapter's complete listings against source/
```

The recording scripts need bash, curl, netcat-openbsd and python3. Set `JAVA25_HOME` to a JDK 25 to also record the
Java 25 halves of Chapters 9 and 22–24. CI (`.github/workflows/java-ci.yml`) runs all of the above on Temurin
JDK 21 and 25.

## LoomLab: Docker experiment laboratory

[![LoomLab Docker](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/loomlab.yml/badge.svg)](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/loomlab.yml)

Run chapter experiments on Java 21 or 25 with configurable CPU and memory limits.
See [LoomLab setup and measurement methodology](lab/README.md). Local results
are exported to `results/` without replacing the book's recordings.

## Chapter index

- [1. Building the First Web Server](chapter01/README.md)
- [2. TCP Streams and Message Framing](chapter02/README.md)
- [3. HTTP Parsing and Protocol Limits](chapter03/README.md)
- [4. Routing, Resource Ownership and Server Lifecycle](chapter04/README.md)
- [5. Thread-per-Connection Architecture](chapter05/README.md)
- [6. Task Execution and Worker Pools](chapter06/README.md)
- [7. Cancellation, Deadlines and Graceful Shutdown](chapter07/README.md)
- [8. Admission Control, Backpressure and Resource Isolation](chapter08/README.md)
- [9. Execution Policies and Asynchronous Task Composition](chapter09/README.md)
- [10. Thread Safety, Race Conditions and Shared State](chapter10/README.md)
- [11. Sharing Objects, Immutability and Safe Publication](chapter11/README.md)
- [12. Concurrent Collections, Caching and Single-Flight Computation](chapter12/README.md)
- [13. Explicit Locks and Advanced Synchronization](chapter13/README.md)
- [14. Atomic Operations, CAS, AQS and the Java Memory Model](chapter14/README.md)
- [15. Deadlocks, Livelocks, Starvation and Liveness](chapter15/README.md)
- [16. Performance, Scalability and Contention](chapter16/README.md)
- [17. Testing Concurrent Programs](chapter17/README.md)
- [18. Observability, Diagnostics and Production Reliability](chapter18/README.md)
- [19. Java NIO and Non-blocking Networking](chapter19/README.md)
- [20. Reactor Pattern and Event-Driven Architecture](chapter20/README.md)
- [21. Asynchronous I/O, Backpressure and Networking Design Trade-offs](chapter21/README.md)
- [22. Project Loom and Virtual Threads](chapter22/README.md)
- [23. Structured Concurrency](chapter23/README.md)
- [24. Scoped Values and Context Propagation](chapter24/README.md)
- [25. Building a Production-Oriented Virtual-Thread Web Container](chapter25/README.md)
- [26. Architecture Evaluation, Production Deployment and the Concurrency Engineering Reference](chapter26/README.md)

## Safety

LoomServer is an educational HTTP implementation. Bind only to loopback; do not expose it to untrusted networks.

## Copyright

Copyright © 2026 Mohamed Ali Bannour. All rights reserved. No additional license is granted by this repository.
