// Listings 3.11 to 3.13, plus the overload read(FrameReader, Deadline) that section 7.3
// and Appendix G describe; that overload was reconstructed for this edition.
// Author review required.
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
final class HttpParser {
  static final int HEADER_LIMIT = 8192, LINE_LIMIT = 4096,
      TARGET_LIMIT = 2048, FIELD_LIMIT = 64, BODY_LIMIT = 16384;
  static final long BUDGET = 2_000_000_000L;
  static final class Error extends IOException {
    private static final long serialVersionUID = 1L;
    final int status;
    Error(int status) { this.status = status; }
  }
  static Error bad() { return new Error(400); }
  static boolean token(String s) {
    return s.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+");
  }
  static int length(String s) throws Error {
    if (!s.matches("[0-9]+")) throw bad();
    int n = 0;
    for (int i=0; i<s.length(); i++) {
      int d = s.charAt(i)-'0';
      if (n > (BODY_LIMIT-d)/10) throw new Error(413);
      n = n*10+d;
    }
    return n;
  }
  /** v0.3 to v0.6: no connection deadline, so the header and the body each get a fresh BUDGET. */
  static HttpRequest read(FrameReader reader) throws IOException {
    return read(reader, Deadline.after(Long.MAX_VALUE, TimeUnit.NANOSECONDS));
  }
  /** v0.7 onward: header and body each get BUDGET, capped by what the deadline has left. */
  static HttpRequest read(FrameReader reader, Deadline deadline) throws IOException {
    byte[] raw = reader.header(HEADER_LIMIT, deadline.cap(BUDGET));
    if (raw == null) return null;
    for (byte b : raw) if (b < 0) throw bad();
    String text = new String(raw, StandardCharsets.US_ASCII);
    String[] lines = text.substring(0,text.length()-4).split("\r\n",-1);
    String[] start = lines[0].split(" ",-1);
    if (start.length!=3 || !token(start[0]) || !start[2].equals("HTTP/1.1")) throw bad();
    if (start[1].length()>TARGET_LIMIT) throw new Error(414);
    if (!start[1].matches("/[A-Za-z0-9/_-]*")) throw bad();
    if (lines[0].length()>LINE_LIMIT || lines.length-1>FIELD_LIMIT) throw new Error(431);
    Map<String,String> fields = new HashMap<>();
    for (int i=1;i<lines.length;i++) {
      String line=lines[i];
      if (line.length()>LINE_LIMIT) throw new Error(431);
      int colon=line.indexOf(':');
      if (colon<1) throw bad();
      String name=line.substring(0,colon), value=line.substring(colon+1);
      if (!token(name) || !value.matches("[\\x20-\\x7e\\t]*")) throw bad();
      if (fields.putIfAbsent(name.toLowerCase(Locale.ROOT),value.strip())!=null) throw bad();
    }
    String host=fields.get("host");
    if (host==null || !host.matches("[A-Za-z0-9.-]+(:[0-9]{1,5})?")) throw bad();
    int colon=host.indexOf(':');
    if (colon>=0 && Integer.parseInt(host.substring(colon+1))>65535) throw bad();
    // Deliberately reject all transfer codings and protocol transitions.
    if (fields.containsKey("transfer-encoding") || fields.containsKey("upgrade")) throw bad();
    if (fields.containsKey("expect")) throw new Error(417);
    int size=length(fields.getOrDefault("content-length","0"));
    if (size>0 && !(start[0].equals("POST") && start[1].equals("/echo"))) throw bad();
    boolean keep=false, close=false;
    if (fields.containsKey("connection")) {
      for (String part:fields.get("connection").split(",",-1)) {
        String option=part.strip();
        if (!token(option)) throw bad();
        if (option.equalsIgnoreCase("keep-alive")) keep=true;
        else if (option.equalsIgnoreCase("close")) close=true;
        else throw bad();
      }
    }
    byte[] body=reader.body(size,BODY_LIMIT,deadline.cap(BUDGET));
    return new HttpRequest(start[0],start[1],fields,body,keep&&!close);
  }
}
