# Chapter 3 — HTTP Parsing and Protocol Limits

Part I · From TCP to HTTP · **LoomServer v0.3**

Bytes that frame cleanly can still be an ambiguous or hostile request. The three-word check of
version 0.2 becomes a strict parser, one refusal at a time: framing before semantics, a named
limit for every dimension of a request, immutable request and response values, and bounded
keep-alive with one reader for the life of the connection.

## Sections

3.1 Step 1: Which of the three words matter? · 3.2 Why would two lengths be dangerous? ·
3.3 Step 2: What may a header field look like? · 3.4 Step 3: Who should know what? ·
3.5 Break it: how long is a number? · 3.6 Step 4: What will the server accept, exactly? ·
3.7 Break it: two requests, one connection · 3.8 Version 0.3 ·
3.9 What version 0.3 is, and what it is not · 3.10 Reproducing this chapter · 3.11 Exercises ·
3.12 Recall · 3.13 References

## What you build

`HttpRequest` and `HttpResponse` (records with defensive copies), `HttpParser` (limits for the
header, a line, the target, the number of fields and the body; a length that cannot overflow;
no transfer codings; `Expect` refused with 417), and LoomServer v0.3: up to four requests per
connection when the client asks for keep-alive, in order, through one `FrameReader`.

What still breaks: the routes are a switch statement, and nothing can stop the server except
killing the process — Chapter 4.

## The programs (`steps/`)

| File | What it shows |
|---|---|
| `Step1Method.java` | method, target and version all checked; 400 versus 405 with `Allow` |
| `Step2Fields.java` | header fields into a map or nothing; Host required |
| `CopyLab.java` | a careless record with an array, and `HttpRequest`'s copies |
| `Step3Messages.java` | read, parse, dispatch, write: values between them |
| `LengthLab.java` | three ways to turn digits into a length; overflow accepted as 5 |
| `Step4Strict.java` | the server hands the reader to `HttpParser`; `/echo` reads a body |
| `PipelineLab.java` | two pipelined requests: a reader per request versus one reader |
| `Step5FreshReader.java` | deliberately broken keep-alive: a new reader for each request |
| `LoomServer.java` | v0.3 |
| `FrameReader.java`, `HttpResponse.java` | identical to `source/` |
| `HttpRequest.java`, `HttpParser.java` | this chapter's versions (Listings 3.6 and 3.11–3.13) |

All programs are compiled together and run from the class path; the servers take an optional
port, default 8080:

```text
javac -d out chapter03/steps/*.java
java -cp out Step4Strict
```

## Tests

No test class of its own. The final `HttpParser`, `HttpRequest` and `HttpResponse` in `source/`
are exercised by `ServerTest` (Chapter 4) and every later test class.

## Recording

```text
bash scripts/record-chapter03.sh
```

The report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md).

## Provenance and notes

- `HttpRequest.java` (Listing 3.6), `HttpResponse.java` (3.7) and `HttpParser.java` (3.11–3.13)
  are printed in full and are in `src/` too. `source/HttpResponse.java` is identical;
  `source/HttpRequest.java` adds the connection deadline of Chapters 7 and 9, and
  `source/HttpParser.java` adds `read(FrameReader, Deadline)` (section 7.3, Appendix G).
- The step programs, the three laboratories and v0.3 `LoomServer` were written for this edition
  around the excerpts the chapter prints; the printed line ranges match these files. Author
  review required.
- `PipelineLab` reports "16 of 124" for a reader per request, as printed, but only 7 of those
  cuts (the divisors of 64, the first request's length) fall exactly between the requests. In the
  other 9 the fresh reader starts one or two bytes into `GET /health` and still parses it,
  because `T` and `ET` are valid method tokens. The lab compares targets, as its output says.
- The pipelined `printf … | nc … | grep -E '^(HTTP|Hello|UP)'` recordings show `Hello WorldHTTP/1.1 …`
  on one line: from Step 3 on a body has no trailing line break, so the next response starts on the
  same line.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
