import java.util.Map;

record HttpRequest(String method, String target,
    Map<String,String> headers, byte[] body,
    boolean keepAlive) {
  HttpRequest {
    headers = Map.copyOf(headers);
    body = body.clone();
  }
  @Override public byte[] body() { return body.clone(); }
}
