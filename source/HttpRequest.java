// Reconstructed for this edition from Chapters 3, 7 and 9: Listing 3.6 plus the
// connection deadline that Chapter 9's handlers read through request.deadline().
// The final class is not printed in full in the book. Author review required.
import java.util.Map;
record HttpRequest(String method, String target,
    Map<String,String> headers, byte[] body,
    boolean keepAlive, Deadline deadline) {
  HttpRequest(String method, String target, Map<String,String> headers,
      byte[] body, boolean keepAlive) {
    this(method,target,headers,body,keepAlive,null);
  }
  HttpRequest withDeadline(Deadline d) {
    return new HttpRequest(method,target,headers,body,keepAlive,d);
  }
  HttpRequest {
    headers = Map.copyOf(headers);
    body = body.clone();
  }
  @Override public byte[] body() { return body.clone(); }
}
