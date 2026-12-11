import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.FutureTask;

public class Context21 {
  private static final ScopedValue<String> ID = ScopedValue.newInstance();
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  public static void main(String[] args) throws Exception {
    check(!ID.isBound());
    ScopedValue.where(ID,"outer").call(() -> {
      check(ID.get().equals("outer"));
      try {
        ScopedValue.where(ID,"inner").run(() -> {
          check(ID.get().equals("inner"));
          throw new IllegalStateException("injected");
        });
      } catch (IllegalStateException expected) { check(ID.get().equals("outer")); }
      try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
        var a = scope.fork(ID::get); var b = scope.fork(ID::get);
        scope.join().throwIfFailed();
        check(a.get().equals("outer") && b.get().equals("outer"));
      }
      var ordinary = new FutureTask<Boolean>(ID::isBound);
      Thread.ofVirtual().start(ordinary);
      check(!ordinary.get());
      return null;
    });
    check(!ID.isBound());


        System.out.println("PASS ScopedValue nesting, exceptional restoration, structured inheritance, ordinary-thread isolation");
    }
}
