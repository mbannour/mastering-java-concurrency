# Mastering Java Concurrency by Building Your Own Web Server

Companion repository for Mohamed Ali Bannour's book, covering LoomServer v1.0, Java 21 and Java 25.

## Status: 446-page revised manuscript — synchronization pending

[![Java 21 and 25 CI](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/java-ci.yml/badge.svg)](https://github.com/mbannour/mastering-java-concurrency/actions/workflows/java-ci.yml)

The current repository contains historical PDF-derived source candidates, not the complete verified companion for the revised 446-page manuscript. The authoritative source archive has not yet been imported. Do not treat these historical listings as the final runnable examples.

The revised manuscript's Appendix D reports 115 intermediate programs, 162 transcripts, 86 regression PASS groups on each of Java 21 and 25, and 337 (Java 21) / 333 (Java 25) checked observations. These are manuscript-reported results, not results from this GitHub checkout.

The new CI matrix checks both JDK versions and fails explicitly when the expected source tree, chapter steps or recording scripts are absent. See [synchronization checklist](BOOK-SYNC.md).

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
