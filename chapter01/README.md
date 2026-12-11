# Chapter 1 — Building the First Web Server

Listing 1.1, recovered from the manuscript. PDF line wrapping normalized; not yet compiled in this repository.

```sh
mkdir -p build
javac --release 21 -d build src/*.java
java -cp build LoomServer 8080
```

In another terminal, run `curl -i http://localhost:8080/hello`. Loopback only.
