import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
/** Bounded FIFO single-flight cache. Lines 30–75 are Listings 12.1 and 12.2; the rest was reconstructed for this edition. Author review required. */
final class ReportCache<K,V> {
  private record Entry<V>(V value, long written) {}
  private static final class Flight<V> {
    final CompletableFuture<V> result = new CompletableFuture<>();
    boolean invalidated;
  }
  private final Map<K,Entry<V>> entries = new LinkedHashMap<>();
  private final Map<K,Flight<V>> flights = new HashMap<>();
  private final int capacity, maxFlights;
  private final long ttl;
  private final LongSupplier clock;
  private long hits, joins, loads, evictions;
  record Stats(int entries, int flights, long hits, long joins,
      long loads, long evictions) {}
  ReportCache(int capacity, int maxFlights, long ttl, LongSupplier clock) {
    if (capacity <= 0 || maxFlights <= 0 || ttl <= 0)
      throw new IllegalArgumentException();
    this.capacity = capacity; this.maxFlights = maxFlights;
    this.ttl = ttl; this.clock = Objects.requireNonNull(clock);
  }
  V get(K key, Deadline deadline, Callable<V> loader) throws Exception {
    Objects.requireNonNull(key); Objects.requireNonNull(deadline);
    Objects.requireNonNull(loader);
    Flight<V> flight;
    boolean owner;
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
    entries.remove(key);
    Flight<V> flight = flights.get(key);
    if (flight != null) flight.invalidated = true;
  }
  synchronized Stats stats() {
    return new Stats(entries.size(), flights.size(), hits, joins, loads, evictions);
  }
}
