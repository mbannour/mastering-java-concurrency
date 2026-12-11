import java.util.function.LongSupplier;

 final class TokenBucket {
   private final int capacity;
   private final double perNano;
   private final LongSupplier clock;
   private double tokens;
   private long last;
   TokenBucket(int capacity, double perSecond, LongSupplier clock) {
     if (capacity <= 0 || !Double.isFinite(perSecond) || perSecond <= 0)


          throw new IllegalArgumentException();
      this.capacity = capacity;
      this.perNano = perSecond / 1_000_000_000.0;
      this.clock = java.util.Objects.requireNonNull(clock);
      tokens = capacity;
      last = clock.getAsLong();
    }
    synchronized boolean tryTake() {
      long now = clock.getAsLong();
      long elapsed = now - last;
      if (elapsed > 0) {
        tokens = Math.min(capacity, tokens + elapsed * perNano);
        last = now;
      }
      if (tokens < 1) return false;
      tokens -= 1;
      return true;
    }
    Router.Handler protect(Router.Handler delegate) {
      java.util.Objects.requireNonNull(delegate);
      return request -> tryTake() ? delegate.handle(request)
          : HttpResponse.text(429, "Too Many Requests", "Rate limit reached");
    }
}
