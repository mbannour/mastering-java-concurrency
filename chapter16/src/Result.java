import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

  record Result(long count, long elapsed, long[] samples) {
    double rate() { return count * 1e9 / elapsed; }
  }
