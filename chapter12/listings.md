# Chapter 12 — Concurrent Collections, Caching and Single-Flight Computation

Every listing, command and transcript that Chapter 12 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 190)

```text
javac -d out source/*.java
javac -cp out -d out chapter12/steps/*.java
java -cp out StampedeLab
```

## StampedeLab (book page 190)

```text
$ java -cp out StampedeLab
get, load, put:  the report was produced 50 times for 50 clients (127 ms)
computeIfAbsent:  the report was produced  1 times for 50 clients (105 ms)
ReportCache:  the report was produced  1 times for 50 clients (111 ms)
Stats[entries=1, flights=0, hits=0, joins=49, loads=1, evictions=0]
```

## BlockedBinLab (book page 191)

```text
$ java -cp out BlockedBinLab
put of a different key in the same bin waited 526 ms for the slow function of another key
```

## Listing 12.1 ReportCache.java (lines 30–52 of 83) — hit, owner or passenger: decided under the lock

Book page 193. Status: excerpt; the same lines of `source/ReportCache.java`.

```java
synchronized (this) {
  if (deadline.remaining() == 0) throw new TimeoutException();
  Entry<V> entry = entries.get(key);
  if (entry != null) {
    if (clock.getAsLong() - entry.written() < ttl) {
      hits++; return entry.value();
    }
    entries.remove(key);
  }
  flight = flights.get(key);
  owner = flight == null;
  if (owner) {
    if (flights.size() >= maxFlights)
      throw new RejectedExecutionException("load capacity");
    flight = new Flight<>();
    flights.put(key, flight); loads++;
  } else {
    if (flight.invalidated)
      throw new RejectedExecutionException("invalidated load draining");
    joins++;
  }
}
if (!owner)
```

## Listing 12.2 ReportCache.java (lines 52–75 of 83) — the slow call holds no lock

Book page 194. Status: excerpt; the same lines of `source/ReportCache.java`.

```java
  if (!owner)
    return flight.result.get(deadline.remaining(), TimeUnit.NANOSECONDS);
  try {
    if (deadline.remaining() == 0) throw new TimeoutException();
    V value = Objects.requireNonNull(loader.call());
    synchronized (this) {
      if (!flight.invalidated) {
        if (entries.size() == capacity) {
          entries.remove(entries.keySet().iterator().next());
          evictions++;
        }
        entries.put(key, new Entry<>(value, clock.getAsLong()));
      }
      flights.remove(key);
    }
    flight.result.complete(value);
    return value;
  } catch (Throwable failure) {
    synchronized (this) { flights.remove(key, flight); }
    flight.result.completeExceptionally(failure);
    throw failure;
  }
}
synchronized void invalidate(K key) {
```

## FlightLab (book page 195)

```text
$ java -cp out FlightLab
t=99,  ttl 100: A1 (still fresh)
t=100, ttl 100: A2 (expired, loaded again)
capacity 2, after loading b and c: Stats[entries=2, flights=0, hits=1, joins=0, loads=4, evictions=1]
a is loaded again: A3 (the oldest entry was evicted)
k invalidated while its load was running; the next get returns: new value
a failed load reaches the caller: backend down
and is not cached; the next get returns: recovered
```

## Version 0.12 (book page 196)

```text
java -cp out LoomServer
$ for i in 1 2 3 4 5; do curl -s http://127.0.0.1:8080/cached-report & done; wait; echo
Report version 1Report version 1Report version 1Report version 1Report version 1
$ curl -s http://127.0.0.1:8080/cache-stats
Stats[entries=1, flights=0, hits=1, joins=3, loads=1, evictions=0]
```
