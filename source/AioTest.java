// Reconstructed for this edition from Chapter 21; not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
final class AioTest {
  static void check(boolean b) { if (!b) throw new AssertionError(); }
  /** Polls state that completion handlers change; bounded so a broken server fails instead of hanging. */
  static void until(BooleanSupplier p) throws Exception {
    long start=System.nanoTime();
    while (!p.getAsBoolean()) {
      if (System.nanoTime()-start>TimeUnit.SECONDS.toNanos(4))
          throw new AssertionError("condition timeout");
      Thread.sleep(2);
    }
  }
  static Socket connect(AioServer s) throws IOException {
    var c=new Socket(); c.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),s.port()),2000);
    c.setSoTimeout(4000); return c;
  }
  static void send(Socket c,String text) throws IOException {
    c.getOutputStream().write(text.getBytes(StandardCharsets.US_ASCII));
  }
  static void sendBytewise(Socket c,String text) throws IOException {
    c.setTcpNoDelay(true);
    var out=c.getOutputStream();
    for (byte b:text.getBytes(StandardCharsets.US_ASCII)) { out.write(b); out.flush(); }
  }
  static String response(Socket c) throws IOException {
    return new String(c.getInputStream().readAllBytes(),StandardCharsets.US_ASCII);
  }
  static String get(AioServer s,String request) throws IOException {
    try(var c=connect(s)) { send(c,request); return response(c); }
  }
  static String req(String path) { return "GET "+path+" HTTP/1.1\r\nHost: localhost\r\n\r\n"; }
  static void closed(Socket c) throws IOException { check(c.getInputStream().read()==-1); }
  static void fragmented() throws Exception {
    var s=new AioServer(0,2,8,5000);
    try (s) {
      s.start();
      try(var a=connect(s)) {
        sendBytewise(a,"GET /hello HTTP/1.1\r\nHost: localhost\r\n\r");
        until(()->s.active()==1);
        check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
        send(a,"\n"); check(response(a).endsWith("\r\n\r\nHello World"));
      }
      String head=get(s,"HEAD /hello HTTP/1.1\r\nHost: localhost\r\n\r\n");
      check(head.startsWith("HTTP/1.1 200")&&head.contains("Content-Length: 11\r\n")&&head.endsWith("\r\n\r\n"));
      check(get(s,"GET /hello HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 400"));
      check(get(s,"POST /hello HTTP/1.1\r\nHost: localhost\r\n\r\n").startsWith("HTTP/1.1 405"));
      until(()->s.active()==0);
    }
    check(s.awaitTermination(5,TimeUnit.SECONDS));
    System.out.println("PASS AIO fragmented header, independent progress, HEAD and invalid request");
  }
  static void capacity() throws Exception {
    var s=new AioServer(0,2,1,5000);
    try (s) {
      s.start();
      try(var a=connect(s)) {
        until(()->s.active()==1);
        try(var b=connect(s)) { closed(b); }
        check(s.rejected()==1 && s.active()==1);
        a.shutdownOutput(); closed(a);
        until(()->s.active()==0);
      }
      check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
      check(s.rejected()==1);
    }
    check(s.awaitTermination(5,TimeUnit.SECONDS));
    System.out.println("PASS AIO capacity refusal, EOF retirement and readmission");
  }
  static void timeout() throws Exception {
    var s=new AioServer(0,2,2,300);
    try (s) {
      s.start();
      try(var a=connect(s)) {
        send(a,"GET /health HTTP/1.1\r\n");
        long start=System.nanoTime();
        closed(a);
        long waited=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
        check(waited>=150 && waited<3000);
      }
      until(()->s.active()==0);
      check(get(s,req("/health")).endsWith("\r\n\r\nUP"));
    }
    check(s.awaitTermination(5,TimeUnit.SECONDS));
    System.out.println("PASS AIO incomplete request timeout and recovery");
  }
  @SuppressWarnings("try") // the explicit close() inside the block is the behaviour under test
  static void shutdown() throws Exception {
    var s=new AioServer(0,2,2,5000);
    try(s) {
      s.start();
      try(var a=connect(s);var b=connect(s)) {
        until(()->s.active()==2);
        s.close(); closed(a); closed(b);
        check(s.awaitTermination(5,TimeUnit.SECONDS));
        check(s.active()==0);
      }
    }
    System.out.println("PASS AIO shutdown closes pending reads and terminates group");
  }
  public static void main(String[] args) throws Exception {
    fragmented(); capacity(); timeout(); shutdown();
  }
}
