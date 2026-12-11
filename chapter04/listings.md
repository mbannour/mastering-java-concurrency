# Chapter 4 — Routing, Resource Ownership and Server Lifecycle

PDF-derived code-like blocks, commands and output in manuscript order. Some blocks are intentionally defective or incomplete; PDF wrapping and indentation may require repair. Recovered Java files are candidates, not a verified chapter build.

## Block 1

```text
                                                      29



 PREDICT

 GET /hello exists; POST /hello does not. GET /missing does not exist. What should the server return?
 A known method disallowed on an existing resource produces 405 and an Allow field; an unknown
 resource produces 404 [2]. Our restricted server does not implement full method recognition and 501
 semantics. HEAD may fall back to GET with response content suppressed by the serializer.
```

## Listing 4.1 Router.java — snapshot for this chapter; the final version is in Appendix G (PDF page 58)

```text
 import java.util.*;
 final class Router {
   @FunctionalInterface interface Handler {
     HttpResponse handle(HttpRequest request);
   }
   private final Map<String, Map<String, Handler>> routes;
   private Router(Map<String, Map<String, Handler>> source) {
     var copy = new HashMap<String, Map<String, Handler>>();
     source.forEach((path, methods) -> copy.put(path, Map.copyOf(methods)));
     routes = Map.copyOf(copy);
   }
   static final class Builder {
     private final Map<String, Map<String, Handler>> routes = new HashMap<>();
     Builder add(String method, String path, Handler handler) {
       Objects.requireNonNull(handler);


        if (!HttpParser.token(method) || !path.matches("/[A-Za-z0-9/_-]*"))
            throw new IllegalArgumentException("Invalid route");
        if (routes.computeIfAbsent(path, k -> new HashMap<>())
            .putIfAbsent(method, handler) != null)
            throw new IllegalArgumentException("Duplicate route");
        return this;
      }
      Router build() { return new Router(routes); }
    }
    HttpResponse dispatch(HttpRequest request) {
      var methods = routes.get(request.target());
      if (methods == null) return HttpResponse.text(404,"Not Found","Not found");
      var handler = methods.get(request.method());
      if (handler == null && request.method().equals("HEAD")) handler = methods.get("GET");
      if (handler != null) return handler.handle(request);
      var allowed = new TreeSet<>(methods.keySet());
      if (allowed.contains("GET")) allowed.add("HEAD");
      return new HttpResponse(405,"Method Not Allowed",new byte[0],
          "text/plain",String.join(", ",allowed));
    }
    static Router defaults() {
      return new Builder()
          .add("GET","/hello",r -> HttpResponse.text(200,"OK","Hello World"))
          .add("GET","/health",r -> HttpResponse.text(200,"OK","UP"))
          .add("POST","/echo",r -> new HttpResponse(200,"OK",r.body(),
          "application/octet-stream",""))
          .build();
    }
}
```

## Block 3 (PDF page 59)

```text
                                                             CLOSING
                                                                                       TERMINATED
       NEW                       RUNNING                      listener
                                                                                            new
     bound, not       run        accept or       close       and active      returns
                                                                                        instance to
      started                     handle                       socket
                                                                                          restart
                                                               closed
```

## Listing 4.2 ManagedServer.java — compiled on JDK 21; exercised by ServerTest and 1 more (PDF page 60)

```text
import java.io.*;
import java.net.*;
final class ManagedServer implements AutoCloseable {
  private final ServerSocket listener;
  private final Router router;
  private final Object guard = new Object();
  private Socket active;
  private boolean started, closed;
  ManagedServer(int port, Router router) throws IOException {
    this.router = java.util.Objects.requireNonNull(router);
    listener = new ServerSocket(port,50,InetAddress.getLoopbackAddress());
  }
  int port() { return listener.getLocalPort(); }
  void run() throws IOException {
    synchronized (guard) {
      if (started || closed) throw new IllegalStateException();
      started = true;
    }
    try {
      while (true) {
        Socket socket;
        try { socket = listener.accept(); }
        catch (SocketException e) {
          synchronized (guard) { if (closed) return; }
          throw e;
        }
        try (socket) {
          synchronized (guard) {
            if (closed) return;
            active = socket;
          }
          try { LoomServer.handle(socket, router); }
          catch (IOException e) { /* isolate connection failure */ }
          finally { synchronized (guard) { active = null; } }
        }
      }
    } finally { close(); }
  }
  @Override public void close() throws IOException {
    synchronized (guard) {
      if (closed) return;
      closed = true;
      try { listener.close(); }
      finally { if (active != null) active.close(); }
    }


    }
}
```

## Listing 4.3 LoomServer.java — snapshot for this chapter; the final version is in Appendix G (PDF page 61)

```text
import java.io.*;
import java.net.*;
public final class LoomServer {
  static final int MAX_REQUESTS = 4;
  static final Router ROUTER = Router.defaults();
  static HttpResponse dispatch(HttpRequest r) { return ROUTER.dispatch(r); }
  static HttpResponse error(int code) {
    String reason=switch(code) {
       case 408 -> "Request Timeout";
       case 413 -> "Content Too Large";
       case 414 -> "URI Too Long";
       case 417 -> "Expectation Failed";
       case 431 -> "Request Header Fields Too Large";
       default -> "Bad Request";
    };
    // Empty error bodies also avoid sending content for malformed HEAD.
    return HttpResponse.text(code,reason,"");
  }
  static void handle(Socket socket) throws IOException {
    handle(socket, ROUTER);
  }
  static void handle(Socket socket, Router router) throws IOException {
    FrameReader reader=FrameReader.socket(socket);
    var out=socket.getOutputStream();
    for (int i=0;i<MAX_REQUESTS;i++) {
       HttpRequest request;
       try { request=HttpParser.read(reader); }
       catch (HttpParser.Error e) { error(e.status).write(out,false,false); return; }
       catch (FrameReader.TooLarge e) { error(431).write(out,false,false); return; }
       catch (EOFException e) { error(400).write(out,false,false); return; }
       catch (SocketTimeoutException e) { error(408).write(out,false,false); return; }
       if (request==null) return;
       boolean keep=request.keepAlive() && i+1<MAX_REQUESTS;
       HttpResponse response;
       try { response = router.dispatch(request); }


        catch (RuntimeException e) {
          HttpResponse.text(500,"Internal Server Error","")
              .write(out,false,request.method().equals("HEAD"));
          return;
        }
        response.write(out,keep,request.method().equals("HEAD"));
        if (!keep) return;
      }
    }
    static void serve(ServerSocket listener) throws IOException {
      while (!listener.isClosed()) {
        try (Socket client=listener.accept()) {
          try { handle(client); } catch (IOException e) { /* isolate client failure */ }
        } catch (SocketException e) { if (!listener.isClosed()) throw e; }
      }
    }
    public static void main(String[] args) throws IOException {
      int port=args.length==0?8080:Integer.parseInt(args[0]);
      try (var server = new ManagedServer(port, ROUTER)) {
        System.out.println("LoomServer listening on port " + server.port());
        server.run();
      }
    }
}
```

## Listing 4.4 LifecycleTest.java — compiled and run on JDK 21: all groups pass (PDF page 62)

```text
import java.net.*;
import java.util.Map;
import java.util.concurrent.*;
public class LifecycleTest {
  static void check(boolean b,String m) { if(!b) throw new AssertionError(m); }
  static HttpRequest req(String method,String path) {
    return new HttpRequest(method,path,Map.of(),new byte[0],false);
  }



             Client                           Shutdown caller                    Run loop and handler

                   1                               GET /gate


                                                                                    handler waits on a
                                                                             2
                                                                                          latch

                                                close(): closes
                                       3      listener and active
                                                    socket

                   4                                  EOF


            The transport is closed, but the handler is still running: task.isDone() is false.

                                                                                      latch released;
                                                                             5
                                                                                      handler returns

                                                                             6         run loop exits
```

## Block 7 (PDF page 63)

```text
   static FutureTask<Void> start(ManagedServer s) {
     var t = new FutureTask<Void>(() -> {s.run(); return null;});
     Thread.ofPlatform().daemon().start(t); return t;
   }
   @SuppressWarnings("try")
   public static void main(String[] args) throws Exception {
     var b = new Router.Builder().add("GET","/a",r -> HttpResponse.text(200,"OK","a"));
     var router = b.build(); b.add("GET","/b",r -> HttpResponse.text(200,"OK","b"));
     check(router.dispatch(req("GET","/b")).status()==404,"snapshot");
     check(router.dispatch(req("HEAD","/a")).status()==200,"HEAD fallback");
     check(router.dispatch(req("POST","/a")).allow().equals("GET, HEAD"),"Allow");
     try { b.add("GET","/a",r -> null); throw new AssertionError("duplicate"); }
     catch(IllegalArgumentException expected) { }
     System.out.println("PASS route snapshot, HEAD fallback, Allow and duplicate registration");
     var custom = new Router.Builder().add("GET","/fail",r -> {throw new IllegalStateException();})
         .add("GET","/ok",r -> HttpResponse.text(200,"OK","ok")).build();
     try(var s = new ManagedServer(0,custom)) {
       var task = start(s); int p=s.port();
       ServerTest.status(p,"GET /fail HTTP/1.1\r\nHost: x\r\n\r\n",500);
       ServerTest.status(p,"GET /ok HTTP/1.1\r\nHost: x\r\n\r\n",200);
       s.close(); s.close(); task.get(5,TimeUnit.SECONDS);


        }
        System.out.println("PASS handler failure isolation and idempotent close");
        var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
        var gate = new Router.Builder().add("GET","/gate",r -> {
           entered.countDown(); try { release.await(); } catch(InterruptedException e)
           {Thread.currentThread().interrupt();}
           return HttpResponse.text(200,"OK","gate"); }).build();
        try(var s=new ManagedServer(0,gate); var client=ServerTest.connect(s.port())) {
           var task=start(s);
           try {
             client.getOutputStream().write("GET /gate HTTP/1.1\r\nHost: x\r\n\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
             check(entered.await(5,TimeUnit.SECONDS),"handler entered");
             s.close(); check(client.getInputStream().read()==-1,"active socket closed");
             check(!task.isDone(),"close is not handler cancellation");
           } finally { release.countDown(); }
           task.get(5,TimeUnit.SECONDS);
        }
        System.out.println("PASS active socket closure; running handler requires cooperation");
    }
}
```

## Block 8 (PDF page 64)

```text
PASS route snapshot, HEAD fallback, Allow and duplicate registration
PASS handler failure isolation and idempotent close
PASS active socket closure; running handler requires cooperation
```
