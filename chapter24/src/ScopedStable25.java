public class ScopedStable25 {
  private static final ScopedValue<String> ID = ScopedValue.newInstance();
  public static void main(String[] args) {
    ScopedValue.where(ID,"request-A").run(() -> System.out.println(ID.get()));
    if (ID.isBound()) throw new AssertionError();
  }
}
