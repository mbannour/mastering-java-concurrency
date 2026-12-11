// Reconstructed for this edition from Chapter 19; not printed in full in the book. Author review required.
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
final class NioTest {
  static void check(boolean b) { if(!b) throw new AssertionError(); }
  static Socket connect(int port) throws IOException {
    var s=new Socket(InetAddress.getLoopbackAddress(),port); s.setSoTimeout(3000); return s;
  }
  static void send(Socket s,String text) throws IOException {
    s.getOutputStream().write(text.getBytes(StandardCharsets.US_ASCII));
  }
  static void sendBytewise(Socket s,String text) throws IOException {
    s.setTcpNoDelay(true);
    var out=s.getOutputStream();
    for(byte b:text.getBytes(StandardCharsets.US_ASCII)) { out.write(b); out.flush(); }
  }
  static String response(Socket s) throws IOException {
    return new String(s.getInputStream().readAllBytes(),StandardCharsets.US_ASCII);
  }
  static String request(int port,String text) throws IOException {
    try(var s=connect(port)) { send(s,text); return response(s); }
  }
  static boolean refused(int port) throws IOException {
    try { new Socket(InetAddress.getLoopbackAddress(),port).close(); return false; }
    catch(ConnectException expected) { return true; }
  }
  /** Accepts at most one byte per call and refuses every other call, as a full send buffer would. */
  static final class OneByteChannel implements WritableByteChannel {
    final ByteArrayOutputStream out=new ByteArrayOutputStream();
    int calls;
    @Override public int write(ByteBuffer b) {
      if(calls++%2==1 || !b.hasRemaining()) return 0;
      out.write(b.get()); return 1;
    }
    @Override public boolean isOpen() { return true; }
    @Override public void close() { }
  }
  static void partialWrite() throws IOException {
    var channel=new OneByteChannel();
    byte[] response="HTTP/1.1 200 OK\r\n\r\nabcdefgh".getBytes(StandardCharsets.US_ASCII);
    var pending=ByteBuffer.wrap(response);
    int attempts=0;
    while(!NioServer.writePending(channel,pending)) {
      attempts++;
      check(pending.position()==channel.out.size());
      check(attempts<4*response.length);
    }
    check(attempts==2*response.length-2);
    check(pending.position()==response.length && !pending.hasRemaining());
    check(java.util.Arrays.equals(channel.out.toByteArray(),response));
    check(NioServer.writePending(channel,pending) && channel.out.size()==response.length);
    System.out.println("PASS partial and zero writes preserve output cursor");
  }
  static void tcp() throws Exception {
    var server=new NioServer(0,8,1500);
    int port=server.port();
    try(var executor=Executors.newSingleThreadExecutor()) {
      var loop=executor.submit(()->{server.run();return null;});
      try {
        try(var slow=connect(port)) {
          sendBytewise(slow,"GET /hello HTTP/1.1\r\nHost: localhost\r\n\r");
          check(request(port,"GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith("\r\n\r\nUP"));
          send(slow,"\n"); check(response(slow).endsWith("\r\n\r\nHello World"));
        }
        var head=request(port,"HEAD /hello HTTP/1.1\r\nHost: localhost\r\n\r\n");
        check(head.startsWith("HTTP/1.1 200")&&head.contains("Content-Length: 11\r\n")&&head.endsWith("\r\n\r\n"));
        check(request(port,"GET /hello HTTP/1.1\r\n\r\n").startsWith("HTTP/1.1 400"));
        check(request(port,"POST /hello HTTP/1.1\r\nHost: localhost\r\n\r\n").startsWith("HTTP/1.1 405"));
        System.out.println("PASS real TCP fragmented request, independent progress, HEAD and invalid header");
        try(var idle=connect(port)) {
          long start=System.nanoTime();
          check(idle.getInputStream().read()==-1);
          long waited=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
          check(waited>=1000 && waited<3000);
        }
        check(request(port,"GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith("\r\n\r\nUP"));
        System.out.println("PASS idle connection deadline and subsequent recovery");
        try(var open=connect(port)) {
          // The accept queue is FIFO: once a later connection is answered, this one is registered.
          check(request(port,"GET /health HTTP/1.1\r\nHost: localhost\r\n\r\n").endsWith("\r\n\r\nUP"));
          server.close();
          check(open.getInputStream().read()==-1);
        }
      } finally { server.close(); }
      loop.get(5,TimeUnit.SECONDS);
      check(server.awaitTermination(2,TimeUnit.SECONDS));
      check(refused(port));
    }
    System.out.println("PASS reactor shutdown and termination");
  }
  public static void main(String[] args) throws Exception { partialWrite(); tcp(); }
}
