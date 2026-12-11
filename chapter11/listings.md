# Chapter 11 — Sharing Objects, Immutability and Safe Publication

Every listing, command and transcript that Chapter 11 prints, in book order, cleaned of PDF artifacts.
Listing code is shown as it stands in the repository file named under each caption, at the line numbers
the book prints; it was compared with the chapter text, ignoring layout and callout markers, and matches.
Callout markers and their notes are in the book only.
Transcripts are the book's recordings; this repository's own are in `steps/transcripts/`.

## Compiling and running the chapter's programs (book page 180)

```text
javac -d out source/*.java
javac -cp out -d out chapter11/steps/*.java
java -cp out MixedConfigLab
```

## MixedConfigLab (book page 180)

```text
$ java -cp out MixedConfigLab
two volatile fields:  25919 of 1000000 readings mixed two editions
one snapshot reference: 0 mixed, 0 went back to an older version
a late publisher offers version 8634 when the current is 8635: accepted = false
```

## Listing 11.1 LiveConfig.java (lines 5–30 of 34) — everything mutable is one reference

Book page 181. Status: excerpt; the same lines of `source/LiveConfig.java`.

```java
record Snapshot(long version, String name,
    boolean maintenance, Set<String> features) {
  Snapshot {
    if (version < 1 || name == null || name.isBlank())
      throw new IllegalArgumentException("invalid config");
    features = Set.copyOf(features);
  }
  String describe() {
    return version + ":" + name + ":" + maintenance + ":"
        + String.join(",", new java.util.TreeSet<>(features));
  }
}
private final AtomicReference<Snapshot> current;
LiveConfig(Snapshot initial) {
  current = new AtomicReference<>(Objects.requireNonNull(initial));
}
Snapshot snapshot() { return current.get(); }
boolean reload(Snapshot next) {
  Objects.requireNonNull(next);
  for (;;) {
    Snapshot old = current.get();
    if (next.version() <= old.version()) return false;
    if (current.compareAndSet(old, next)) return true;
  }
}
static LiveConfig defaults() {
```

## EscapeLab (book page 182)

```text
$ java -cp out EscapeLab
a listener called from the constructor read the final field limit = 0
after the constructor returned, limit = 64
record holding the caller's set, after the caller adds to it: [experimental, search]
record holding Set.copyOf:  [search]
```

## Listing 11.2 Escaping.java (lines 1–8 of 8) — deliberately broken: published before it is built

Book page 182. Status: complete; verbatim in `source/` and `chapter11/src/`.

```java
final class Escaping {
  static volatile Escaping current;
  final int limit;
  Escaping() {
    current = this;
    limit = 64;
  }
}
```

## ThreadLocalLab (book page 184)

```text
$ java -cp out ThreadLocalLab
no cleanup:  the next request on that worker sees user = alice
with finally: the next request on that worker sees user = null
set on the submitting thread, read inside a pool task:  user = null
```

## Listing 11.3 RequestContext.java (lines 7–17 of 18) — every entry has an exit

Book page 184. Status: excerpt; the same lines of `source/RequestContext.java`.

```java
static <T> T within(LiveConfig.Snapshot value, Supplier<T> action) {
  Objects.requireNonNull(value);
  Objects.requireNonNull(action);
  var previous = LOCAL.get();
  LOCAL.set(value);
  try { return action.get(); }
  finally {
    if (previous == null) LOCAL.remove();
    else LOCAL.set(previous);
  }
}
```

## Listing 11.4 LazyService.java (lines 1–6 of 6) — the holder idiom

Book page 185. Status: complete; verbatim in `source/` and `chapter11/src/`.

```java
final class LazyService {
  private static class Holder {
    static final Object INSTANCE = new Object();
  }
  static Object instance() { return Holder.INSTANCE; }
}
```

## Version 0.11 (book page 185)

```text
java -cp out LoomServer
$ curl -s http://127.0.0.1:8080/config
1:LoomServer:false:reports,search
```
