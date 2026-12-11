// Reconstructed for this edition from Chapter 20; not printed in full in the book. Author review required.
import java.net.Socket;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
final class ReactorTest {
  static void check(boolean b) { if(!b) throw new AssertionError(); }
  static String req(int port,String path) throws Exception {
    return NioTest.request(port,"GET "+path+" HTTP/1.1\r\nHost: localhost\r\n\r\n");
  }
  static Socket send(int port) throws Exception {
    Socket s=NioTest.connect(port);
    NioTest.send(s,"GET /work HTTP/1.1\r\nHost: localhost\r\n\r\n");
    return s;
  }
  /** Polls state that only the event loop changes; bounded so a broken server fails instead of hanging. */
  static void until(BooleanSupplier condition) throws InterruptedException {
    long start=System.nanoTime();
    while(!condition.getAsBoolean()) {
      check(System.nanoTime()-start<TimeUnit.SECONDS.toNanos(3));
      Thread.sleep(1);
    }
  }
  static void overload() throws Exception {
    var entered=new CountDownLatch(1);
    var release=new CountDownLatch(1);
    var calls=new AtomicInteger();
    var server=new ReactorServer(0,8,5000,1,1,()->{
      int n=calls.incrementAndGet(); entered.countDown();
      if(!release.await(5,TimeUnit.SECONDS)) throw new IllegalStateException();
      if(n==3) throw new IllegalStateException("injected");
      return "Work done";
    });
    try(var executor=Executors.newSingleThreadExecutor()) {
      int port=server.port(); var loop=executor.submit(()->{server.run();return null;});
      try(var first=send(port)) {
        check(entered.await(3,TimeUnit.SECONDS));
        try(var second=send(port)) {
          until(()->server.availableReservations()==0);
          check(req(port,"/health").endsWith("UP"));
          check(req(port,"/work").startsWith("HTTP/1.1 503"));
          release.countDown();
          check(NioTest.response(first).endsWith("Work done"));
          check(NioTest.response(second).endsWith("Work done"));
        }
        check(req(port,"/work").startsWith("HTTP/1.1 500"));
        check(req(port,"/work").endsWith("Work done"));
        until(()->server.availableReservations()==2);
        check(calls.get()==4);
      } finally { release.countDown(); server.close(); }
      loop.get(5,TimeUnit.SECONDS); check(server.awaitTermination(1,TimeUnit.SECONDS));
      check(server.awaitWorkers(3,TimeUnit.SECONDS));
    }
    System.out.println("PASS reactor offload, health progress, bounded rejection and failure recovery");
  }
  static void stale() throws Exception {
    var entered=new CountDownLatch(1);
    var release=new CountDownLatch(1);
    var server=new ReactorServer(0,8,300,1,1,()->{
      entered.countDown(); release.await(); return "late";
    });
    try(var executor=Executors.newSingleThreadExecutor()) {
      int port=server.port(); var loop=executor.submit(()->{server.run();return null;});
      try(var first=send(port)) {
        check(entered.await(3,TimeUnit.SECONDS));
        check(NioTest.response(first).isEmpty());
        check(server.availableReservations()==1 && server.staleCompletions()==0);
        release.countDown();
        until(()->server.staleCompletions()==1);
        check(server.availableReservations()==2);
        check(req(port,"/health").endsWith("UP"));
      } finally { release.countDown(); server.close(); }
      loop.get(5,TimeUnit.SECONDS); check(server.awaitWorkers(3,TimeUnit.SECONDS));
    }
    System.out.println("PASS expired connection retains reservation until late completion is discarded");
  }
  public static void main(String[] args) throws Exception { overload(); stale(); }
}
