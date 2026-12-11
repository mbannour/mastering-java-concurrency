// Written for this edition from Chapter 17: SplitUpdate with the split get/set replaced by
// incrementAndGet, as the chapter describes. Requires the JCStress harness; not compiled or executed.
// Author review required.
package loomlab;
import java.util.concurrent.atomic.AtomicInteger;
import org.openjdk.jcstress.annotations.*;
import org.openjdk.jcstress.infra.results.I_Result;
@JCStressTest
@Outcome(id="2", expect=Expect.ACCEPTABLE,
desc="Both updates preserved")
@Outcome(expect=Expect.FORBIDDEN, desc="Unexpected result")
@State
public class AtomicUpdate {
  private final AtomicInteger counter = new AtomicInteger();
  @Actor public void first() { counter.incrementAndGet(); }
  @Actor public void second() { counter.incrementAndGet(); }
  @Arbiter public void observe(I_Result r) { r.r1 = counter.get(); }
}
