import java.io.*;
import java.nio.charset.StandardCharsets;

record HttpResponse(int status, String reason, byte[] body,
    String contentType, String allow) {
  HttpResponse { body = body.clone(); }
  @Override public byte[] body() { return body.clone(); }
  static HttpResponse text(int status, String reason, String text) {
    return new HttpResponse(status, reason,
        text.getBytes(StandardCharsets.UTF_8),
        "text/plain; charset=utf-8", "");
  }
  void write(OutputStream out, boolean keep, boolean head)
      throws IOException {
    String fields = "HTTP/1.1 " + status + " " + reason + "\r\n"
        + "Content-Type: " + contentType + "\r\n"
        + "Content-Length: " + body.length + "\r\n"
        + (allow.isEmpty() ? "" : "Allow: " + allow + "\r\n")
        + "Connection: " + (keep ? "keep-alive" : "close") + "\r\n\r\n";
    out.write(fields.getBytes(StandardCharsets.US_ASCII));
    if (!head) out.write(body);
    out.flush();


    }
}
