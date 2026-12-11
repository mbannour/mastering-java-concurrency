import java.io.*;
import java.net.*;

public final class LoomServer {
  static final int MAX_REQUESTS = 4;
  static HttpResponse dispatch(HttpRequest r) {
    if (r.method().equals("POST") && r.target().equals("/echo"))
         return new HttpResponse(200,"OK",r.body(),"application/octet-stream","");
    if (!r.method().equals("GET") && !r.method().equals("HEAD"))
         return new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","GET, HEAD");
    return switch (r.target()) {
       case "/hello" -> HttpResponse.text(200,"OK","Hello World");
       case "/health" -> HttpResponse.text(200,"OK","UP");
       case "/echo" -> new HttpResponse(405,"Method Not Allowed",new byte[0],"text/plain","POST");
       default -> HttpResponse.text(404,"Not Found","Not found");
    };
  }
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
       dispatch(request).write(out,keep,request.method().equals("HEAD"));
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
      try (var listener=new ServerSocket()) {
        listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),port));
        System.out.println("LoomServer listening on "+listener.getLocalSocketAddress());
        serve(listener);
      }
    }
}
