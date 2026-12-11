# Chapter 26 — Architecture Evaluation, Production Deployment and the Concurrency Engineering Reference

Part VI · Modern Java and Project Loom · **LoomServer v1.0**

Five execution architectures, one identical request. The comparison shows that on a short request the
models do not differ much in how fast they work; they differ in what a waiting connection costs.

## Sections

- 26.1 Choosing
- 26.2 What was verified, and what was not
- 26.3 Part VI in review
- 26.4 The engineering contract
- 26.5 Reproducing this chapter
- 26.6 Exercises
- 26.7 Recall
- 26.8 References

## What was compared

The five servers of the book, each from its own `main`, each in its own JVM:

| Label | Server | Started as |
|---|---|---|
| platform pool | `LoomServer` (Appendix G: `DeadlineServer`, `ResourceRoutes`), eight workers, 128 queue slots | `java -cp out LoomServer <port> 8 128` |
| selector | `NioServer` (Chapter 19) | `java -cp out NioServer <port>` |
| reactor | `ReactorServer` (Chapter 20) | `java -cp out ReactorServer <port>` |
| completion | `AioServer` (Chapter 21) | `java -cp out AioServer <port>` |
| virtual threads | `VirtualServer` (Chapter 22) | `java -cp out VirtualServer <port>` |

## Steps

```text
javac -d out source/*.java
javac -cp out -d out chapter26/steps/*.java
```

| Program | What it shows | Run |
|---|---|---|
| `HealthLoad` | 16 closed-loop clients × 50 requests of `GET /health`, a new connection each, three trials after an untimed warm-up: goodput lowest/median/highest, median p99, failed requests | `java -cp out HealthLoad --header`, then `java -cp out HealthLoad <label> <port>` |
| `IdleClients` | Chapter 5's silent clients, reused: 100 connections that send nothing | `java -cp out IdleClients 100 <port>` |

## Reproducing

```text
bash scripts/record-chapter26.sh
```

The script starts each server on a free port, runs HealthLoad, then opens 100 silent connections, times
one `curl` health check while they are held and counts the JVM's platform threads with `jcmd`. Then it
releases the silent clients and stops the server. It takes about 25 seconds. Everything in the first table
is a timing and varies; the checks are only that every server answered every request (zero failed) and
reported its range. In the second table the check is that the pool's health check waits for the silent
clients to leave, and that the other four answer within a few tenths of a second with a few tens of
platform threads.

**Deviation from the book:** the book's silent clients stay connected for two seconds, and its pool
answers after 1.9 s. Here the pool is `LoomServer` (v0.7's `DeadlineServer`), whose two-second queue
deadline would close a health check that waited longer than two seconds in the queue. The script
therefore holds the silent clients for one second, and the pool's health check is answered after about
1.3 s on the recording machine. The shape the text relies on (the pool waits for the silent clients; the
other four do not) is the same.

## Provenance

- Every program in `steps/` was written for this edition. `IdleClients.java` is a copy of
  `chapter05/steps/IdleClients.java`. The manuscript's own comparison script (`http_compare.py` in an
  earlier draft) was not supplied.
- The timings printed in the book are this edition's recordings; the manuscript's own result tables came
  from a different machine and are not reprinted (Appendix D).
- `listings.md` lists every command and transcript of this edition's chapter.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
