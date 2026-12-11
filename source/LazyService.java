final class LazyService {
  private static class Holder {
    static final Object INSTANCE = new Object();
  }
  static Object instance() { return Holder.INSTANCE; }
}
