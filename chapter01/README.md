# Chapter 1 — Building the First Web Server

Part I · From TCP to HTTP · **LoomServer v0.1**

From an empty file to a sequential web server on the loopback address, in six runnable
programs. Each one shows something you can see in a terminal and stops being enough for a
reason you watch happen.

## Sections

1.1 Step 1: Can anything reach us? · 1.2 Step 2: What did the client actually say? ·
1.3 Step 3: Hello World · 1.4 Step 4: Why did it stop after one visitor? ·
1.5 Step 5: Why does every address get the same answer? · 1.6 Break it: the visitor who says nothing ·
1.7 Understand: one thread, one conversation · 1.8 A first bound: how long is too long? ·
1.9 Break it again: a request in two pieces · 1.10 Break it once more: a request nobody should believe ·
1.11 Four kinds of fact · 1.12 What version 0.1 is, and what it is not · 1.13 Reproducing this chapter ·
1.14 Exercises · 1.15 Recall · 1.16 References

## What you build

LoomServer v0.1 (`steps/LoomServer.java`): one thread, loopback only, one read of at most
4,096 bytes per request, a two-second read timeout that answers a silent client with 408,
`/hello` and `/health`, 404 for everything else.

What still breaks: one read is taken for one request, so a valid request that arrives in two
pieces is answered 400 — Chapter 2.

## The programs (`steps/`)

| File | What it shows | What it leaves undone |
|---|---|---|
| `Step1Listen.java` | a listening socket produces a connected socket | nobody is listened to |
| `Step2Read.java` | one read, printed: an HTTP request is a few lines of text | the client gets no reply |
| `Step3Hello.java` | a complete HTTP response written by hand | the server stops after one visitor |
| `Step4Loop.java` | accept, handle, repeat | every address gets the same answer |
| `Step5Route.java` | the request line chooses the reply | one silent client stops everybody |
| `LoomServer.java` | v0.1: a read timeout bounds one silent client | one read per request |

Run a step with the source launcher, from the repository root, and drive it from another terminal:

```text
java chapter01/steps/Step1Listen.java
curl -sS http://127.0.0.1:8080/hello
```

Steps 1 to 5 listen on port 8080, exactly as printed; `LoomServer` takes the port as an optional
argument (`java chapter01/steps/LoomServer.java 9090`).

## Tests

This chapter has no test class of its own; its behaviour is checked by the recording script.
The protocol it starts is regression-tested from Chapter 4 on by `ServerTest` in `source/`.

## Recording

```text
bash scripts/record-chapter01.sh
```

compiles the six programs with `javac --release 21 -Xlint:all`, runs each one on a free loopback
port (steps 1 to 5 from a copy whose 8080 is replaced by that port), drives them with curl and
nc, writes `steps/transcripts/`, and checks every observation the chapter relies on. The
report is [`steps/VERIFICATION.md`](steps/VERIFICATION.md). Client port numbers in server logs
are masked as `PORT`.

## Provenance

- `Step1Listen.java` is Listing 1.1, printed whole; `src/Step1Listen.java` is the same file.
- The other five programs were written for this edition around the excerpts the chapter prints
  (Listings 1.2 to 1.8); the printed line ranges and file lengths match these files. Their first
  comment says what each leaves undone. Author review required.
- [`listings.md`](listings.md) holds every listing and transcript of this edition's chapter; each
  listing was checked against its file.

Copyright © 2026 Mohamed Ali Bannour. All rights reserved.
