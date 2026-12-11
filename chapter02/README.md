# Chapter 2 — TCP Streams and Message Framing

Part I · From TCP to HTTP · **LoomServer v0.2**

One read is never one message. The repair takes five steps, because each obvious fix uncovers
the next problem, and ends in `FrameReader`: a connection-confined reader that finds where a
header ends however the stream is cut, keeps the bytes it read ahead, and charges every read
to one time budget.

## Sections

2.1 Step 1: Why not just keep reading? · 2.2 Break it: a client in no hurry ·
2.3 Step 2: How long may a whole request take? · 2.4 Break it: a header that never ends ·
2.5 Step 3: How much is a server prepared to keep? ·
2.6 Break it: what happened to the bytes after the blank line? ·
2.7 Step 5: Where should the leftover bytes live? · 2.8 FrameReader: the reader LoomServer keeps ·
2.9 Version 0.2 · 2.10 What version 0.2 is, and what it is not · 2.11 Reproducing this chapter ·
2.12 Exercises · 2.13 Recall · 2.14 References

## What you build

`FrameReader` (68 lines, final — every later server reads through it) and LoomServer v0.2,
which asks the reader for a header within 8,192 bytes and a two-second budget: too slow is
408, too big is 431, stopped halfway is 400.

What still breaks: the server knows where a request ends and nothing about what is in it;
`DELETE /hello WHATEVER` is still answered Hello World — Chapter 3.

## The programs (`steps/`)

| File | What it shows |
|---|---|
| `Step1UntilBlankLine.java` | read until CR LF CR LF; a per-read timeout never fires for a slow client |
| `Step2Budget.java` | one elapsed budget for the whole header; memory is still unbounded |
| `Step3Limit.java` | a size limit and one look at each byte; read-ahead is dropped |
| `Step4Leftover.java` | two requests in one stream: the second is lost (no network) |
| `Step5Reader.java` | a reader that keeps its buffer, under every one of 81 cuts (no network) |
| `SlowClient.java` | a client that sends one byte every N ms (`SlowClient 200 [port]`) |
| `FrameReader.java` | byte for byte `source/FrameReader.java` |
| `FrameLab.java` | FrameReader under cuts, limits, the two kinds of end, and a slow source |
| `LoomServer.java` | v0.2 |

The server steps and `SlowClient` are self-contained (`java chapter02/steps/Step2Budget.java`);
they take an optional port, default 8080. `FrameLab` and `LoomServer` need `FrameReader`, so
compile the directory:

```text
javac -d out chapter02/steps/*.java
java -cp out FrameLab
java -cp out LoomServer
```

## Tests

No test class of its own. `FrameReader` is exercised by `ServerTest` and every server generation;
`FrameLab` covers the cases a socket cannot be relied on to produce.

## Recording

```text
bash scripts/record-chapter02.sh
```

compiles the directory with `-Xlint:all`, checks that `steps/FrameReader.java` is identical to
`source/FrameReader.java`, runs every step and experiment on free loopback ports, and checks each
recording; the report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Provenance

- `FrameReader.java` is Listings 2.10 to 2.14, printed in full; `src/FrameReader.java` is the same file.
- The step programs, `SlowClient`, `FrameLab` and v0.2 `LoomServer` were written for this edition
  around the excerpts the chapter prints (Listings 2.1 to 2.9 and 2.15); the printed line ranges
  match these files. Author review required.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
