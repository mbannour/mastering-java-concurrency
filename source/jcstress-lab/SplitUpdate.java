package loomlab;
import java.util.concurrent.atomic.AtomicInteger;
import org.openjdk.jcstress.annotations.*;
import org.openjdk.jcstress.infra.results.I_Result;
@JCStressTest
@Outcome(id="2", expect=Expect.ACCEPTABLE,
desc="Both updates preserved")
@Outcome(id="1", expect=Expect.FORBIDDEN,
desc="Lost update violates counter contract")
@Outcome(expect=Expect.FORBIDDEN, desc="Unexpected result")
@State
public class SplitUpdate {
  private final AtomicInteger counter = new AtomicInteger();
  @Actor public void first() { counter.set(counter.get()+1); }
  @Actor public void second() { counter.set(counter.get()+1); }
  @Arbiter public void observe(I_Result r) { r.r1 = counter.get(); }
}
