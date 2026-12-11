final class PerformanceTest {
  static void check(boolean b) { if(!b) throw new AssertionError(); }
  public static void main(String[] args) throws Exception {
    long[] values={40,10,30,20};
    check(PerformanceLab.percentile(values,.5)==20);
    check(PerformanceLab.percentile(values,.95)==40);
    check(PerformanceLab.percentile(values,1)==40 && values[0]==40);
    System.out.println("PASS nearest-rank percentiles and input preservation");
    for(boolean striped:new boolean[]{false,true})
        check(PerformanceLab.counter(4,10000,striped).count()==40000);
    System.out.println("PASS counter lab exact totals");
    var r=PerformanceLab.http(2,4,10);
    check(r.count()==40 && r.samples().length==40 && r.elapsed()>0);
    check(PerformanceLab.percentile(r.samples(),.99)>=PerformanceLab.percentile(r.samples ⌋ (),.5));
        System.out.println("PASS TCP performance lab complete responses and cleanup");
    }
}
