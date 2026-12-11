package loomlab;
import java.util.concurrent.atomic.AtomicInteger;
import org.openjdk.jcstress.annotations.*;
import org.openjdk.jcstress.infra.results.I_Result;

public class SplitUpdate {
  private final AtomicInteger counter = new AtomicInteger();
  @Actor public void first() { counter.set(counter.get()+1); }
  @Actor public void second() { counter.set(counter.get()+1); }
  @Arbiter public void observe(I_Result r) { r.r1 = counter.get(); }
}
