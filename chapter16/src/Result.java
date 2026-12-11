 record Result(long count, long elapsed, long[] samples) {
   double rate() { return count * 1e9 / elapsed; }
 }
