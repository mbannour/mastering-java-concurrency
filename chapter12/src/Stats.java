import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;

  record Stats(int entries, int flights, long hits, long joins,


       long loads, long evictions) {}
