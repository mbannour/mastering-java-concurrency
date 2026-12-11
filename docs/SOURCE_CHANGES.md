# Source changes and provenance

Appendix D of the book says that this file "lists each file with its purpose". The repository was rebuilt from the
revised 446-page edition (PDF SHA-256 in [BOOK-SYNC.md](../BOOK-SYNC.md)), because the original source archive was
not available. Every file below is in the default package under `source/`. Each one compiles with
`javac --release 21 -Xlint:all -Werror` on JDK 21 and JDK 25, and also with `--release 25` on JDK 25.

Provenance categories:

- **Verbatim**: the book prints the complete class, and the file reproduces it with the PDF typesetting artifacts
  removed.
- **Printed excerpts + reconstruction**: the book prints part of the class as listings, with the stated line
  ranges. Those lines are verbatim at the printed line numbers, the file has the line count the book states, and
  the rest was written to match the behaviour the chapter describes.
- **Reconstructed**: the book describes the class or calls it but does not print it. Written for this edition.
- **Written for this edition**: new code, mostly tests that the book names without printing.

Every file that is not verbatim carries an "Author review required" header, either in the file or, where a header
would shift the book's printed line numbers, in the chapter README.

## Protocol and routing core (Part I, Chapters 1–4)

| File | Purpose | Provenance |
|---|---|---|
| FrameReader | Header and body framing over a byte source, with size and time budgets | Verbatim (Chapter 2); byte-identical to `chapter02/steps/FrameReader.java` |
| HttpParser | Request-line, header and body parsing with protocol limits | Listings 3.11–3.13, plus the `read(FrameReader, Deadline)` overload described in Chapter 7 |
| HttpRequest | Immutable request record, with the connection deadline from Chapter 9 | Reconstructed (Listing 3.6 + Chapters 7 and 9) |
| HttpResponse | Immutable response record and its serialisation | Verbatim (Listing 3.7) |
| Router | Immutable route table, HEAD fallback, 404/405 with Allow, optional metrics | Verbatim (Appendix G) |
| ManagedServer | v0.4 sequential server with an idempotent close | Verbatim (Listings 4.6–4.7) |
| LoomServer | Shared blocking connection loop, and the final CLI | Verbatim (Appendix G), including `main` |
| ResourceRoutes | Every route of the final blocking server (Chapters 4–15) | Verbatim (Appendix G) |
| ServerTest | v0.4 protocol regression (4 groups) | Verbatim (Appendix G) |
| LifecycleTest | Route snapshot, failure isolation and close semantics (3 groups) | Reconstructed (Chapter 4) |

## Thread-based execution (Part II, Chapters 5–9)

| File | Purpose | Provenance |
|---|---|---|
| ConcurrentServer | v0.5 bounded thread per connection | Printed excerpts (Listings 5.2, 5.3) + reconstruction |
| PoolServer | v0.6 fixed workers, bounded pending sockets | Printed excerpts (Listings 6.2–6.4) + reconstruction |
| Deadline | Monotonic budget shared by successive operations | Verbatim (Listing 7.1) |
| DeadlineServer | v0.7 deadlines from accept, lazy queue expiry, two-phase shutdown | Printed excerpts (Listings 7.2, 7.3) + reconstruction |
| Bulkhead | Semaphore admission for one resource (503 when full) | Verbatim (Listing 8.1); the 4 import/comment lines are not printed |
| TokenBucket | Rate limit with an injectable clock (429) | Printed excerpt (Listing 8.2) + reconstruction |
| AsyncWork | Bounded executor with permits for CompletableFuture stages | Printed excerpt (Listing 9.1) + reconstruction |
| Dashboard | Two-branch aggregation with a 750 ms cap | Printed excerpt (Listing 9.2) + reconstruction |
| ConcurrentTest, PoolTest, CancellationTest, AdmissionTest, AsyncTest | Regression groups 4/4/5/6/6 | Reconstructed |

## Shared state (Part III, Chapters 10–14)

| File | Purpose | Provenance |
|---|---|---|
| MaintenanceSignal, SynchronizedCounter | Chapter 10's minimal visibility and atomicity examples | Verbatim |
| RequestMetrics | Consistent request counters under one monitor | Printed excerpts (Listings 10.3, 10.4) + reconstruction |
| SessionRegistry | Capacity-bounded registry (CREATED / EXISTS / FULL) | Printed excerpt (Listing 10.5) + reconstruction |
| LiveConfig | Immutable snapshot published through AtomicReference | Printed excerpt (Listing 11.1) + reconstruction |
| Escaping, LazyService | Unsafe publication example; holder-idiom lazy initialisation | Verbatim |
| RequestContext | Per-request configuration snapshot with restoration | Partly printed (Chapter 11) + reconstruction |
| ReportCache, CacheRoutes | Bounded single-flight cache; its routes | Printed excerpts (Listings 12.1, 12.2) + reconstruction; CacheRoutes reconstructed |
| ResourceRegistry, AdvancedLocks, LockRoutes | Timed slots, read/write and stamped locks; their routes | Printed excerpts (Listings 13.1–13.3) + reconstruction; LockRoutes reconstructed |
| AdmissionGate | AQS-based gate with timed acquisition and over-release detection | Printed excerpts (Listings 14.2, 14.3) + reconstruction |
| PublicationTest, CacheTest, LockTest | Regression groups 6/7/7 | Reconstructed |

## Reliability and performance (Part IV, Chapters 15–18)

| File | Purpose | Provenance |
|---|---|---|
| OrderedLedger | Two accounts with a global lock order | Printed excerpt (Listing 15.1) + reconstruction |
| PerformanceLab | Fixed-work counter and HTTP measurements; nearest-rank percentile | Printed excerpt (Listing 16.1) + reconstruction |
| ConcurrencyTestingLab | Forced interleavings, phased rounds, real-TCP fault injection (5 groups) | Printed excerpts (Listings 17.1, 17.2) + reconstruction |
| DispatchTelemetry | JSON dispatch log, fixed-bucket histogram, readiness flag, custom JFR event | Printed excerpts (Listings 18.1–18.3) + reconstruction |
| LivenessTest, PerformanceTest | Regression groups 5/3 | Reconstructed |
| jcstress-lab/SplitUpdate, AtomicUpdate | JCStress examples of Chapter 17 | SplitUpdate verbatim; AtomicUpdate reconstructed. Need the JCStress harness; **not compiled or executed** (as the book states) |

## Non-blocking networking (Part V, Chapters 19–21)

| File | Purpose | Provenance |
|---|---|---|
| NioServer | Single selector thread, explicit read/write state | Printed excerpts (Listings 19.1–19.4) + reconstruction |
| ReactorServer | Selector plus bounded workers, completion mailbox, stale results | Printed excerpts (Listings 20.1–20.3) + reconstruction |
| AioServer | Completion-handler server with an admission monitor | Printed excerpts (Listings 21.1–21.4) + reconstruction |
| NioTest, ReactorTest, AioTest | Regression groups 4/2/4 | Reconstructed |

## Virtual threads (Part VI, Chapters 22–26)

| File | Purpose | Provenance |
|---|---|---|
| VirtualServer | One virtual thread per connection with connection admission | Printed excerpts (Listings 22.1, 22.2) + reconstruction |
| VirtualThreadLab | The 128-task waiting experiment (CSV) | Reconstructed |
| RequestScope | Structured two-child fan-out on stable APIs | Printed excerpt (Listing 23.1) + reconstruction |
| StructuredServer | `/overview` with admission around the scope | Printed excerpt (Listing 23.2) + reconstruction |
| ContextServer | Explicit immutable request context | Printed excerpts (Listings 24.1, 24.2) + reconstruction |
| VirtualServerTest | Regression groups (3) | Reconstructed; includes the correction Appendix D describes (it waits for the previous connection's deregistration before filling capacity) |
| StructuredTest, ContextTest | Regression groups 4/4 | Written for this edition, as Appendix D states |
| StepContainer | Chapter 25's container: filters, one immutable context per request, admission, structured fan-out, drain then force | Printed excerpts (Listings 25.1–25.4, from the manuscript's WebContainer) + reconstruction, as Chapter 25 itself states |
| preview/java21/Preview21, Context21 | StructuredTaskScope and ScopedValue on Java 21 (`--enable-preview`) | Verbatim (Chapters 23, 24) |
| preview/java25/Preview25, ScopedStable25 | Java 25 StructuredTaskScope preview and final ScopedValue | Verbatim (Chapters 23, 24) |

## Chapter programs and scripts

- `chapterNN/steps/`: the intermediate programs of each chapter, including the deliberately insufficient ones,
  each marked in its first comment. All were written for this edition from the chapter text. Each chapter's
  README names the files and any deviation.
- `chapterNN/src/`: complete listings only, compiled against `source/` by `scripts/compile-chapter.sh`.
- `scripts/record-chapterNN.sh`: replays the chapter's experiments, writes `steps/transcripts/` and
  `steps/VERIFICATION.md`, and fails if any checked observation is missing. The scripts share `scripts/lib.sh` and
  the `scripts/partN-helpers.sh` files.
- `scripts/run-tests.sh`: compiles `source/` and runs the 19 regression classes, requiring exactly 86 PASS groups.

## Known differences from the book

Each chapter README records its own deviations. These are the ones a reader is most likely to notice:

- Machine-dependent figures (thread counts, timings, socket-buffer sizes, throughput) differ from the printed
  transcripts. The recording scripts check shapes and ranges, never these exact numbers.
- Chapter 3 PipelineLab prints the book's "16 of 124", but only 7 of those cuts fall exactly between the two
  requests. In the other 9, the reader starts inside `GET /health` and still accepts the remainder as a valid method
  token.
- Chapter 3's pipelined `nc` transcripts show `Hello WorldHTTP/1.1 …` on one line, because response bodies have no
  trailing newline.
- Chapter 18's printed transcript and the prose disagree on which request id failed. Ids depend on arrival order,
  so the recording checks counts.
- Chapter 19 ShortWriteLab: on some kernels several partial writes happen before `write()` returns 0.
- Chapter 25's third program, KeepAliveDrainLab, is not in the book. It demonstrates the drain limitation that §25.3 states
  in prose.
- Chapter 26 holds the 100 silent clients for 1 s, not the book's 2 s. The final LoomServer's 2 s queue deadline would
  otherwise expire the pool's queued health check, and it would be closed unanswered. The pool still answers only after
  the silent clients leave.
- The optional JMH project mentioned in Chapter 16 is not included, because the book does not give its location.
