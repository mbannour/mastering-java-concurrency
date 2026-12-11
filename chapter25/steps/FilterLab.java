// Step 1: two filters around an endpoint, built with StepContainer.pipeline (source/). Each filter prints on the
// way in and, in finally, on the way out; in the second run B answers without calling next. Deterministic.
// It shows ordering only: no filter here touches a socket, a permit or a deadline. Written for this edition.
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class FilterLab {
  static StepContainer.Filter tracing(String name) {
    return (request, context, next) -> {
      System.out.println("   " + name + " enters");
      try { return next.handle(request, context); }
      finally { System.out.println("   " + name + " exits"); }
    };
  }

  static StepContainer.Filter refusing(String name) {
    return (request, context, next) -> {
      System.out.println("   " + name + " refuses");
      return HttpResponse.text(403, "Forbidden", "Refused by " + name);
    };
  }

  static void run(String title, List<StepContainer.Filter> filters) {
    StepContainer.Endpoint endpoint = (request, context) -> {
      System.out.println("   endpoint runs");
      return HttpResponse.text(200, "OK", "done");
    };
    var request = new HttpRequest("GET", "/", Map.of(), new byte[0], false);
    var context = new StepContainer.Context("filter-lab", LiveConfig.defaults().snapshot(),
        Deadline.after(1, TimeUnit.SECONDS));
    System.out.println(title);
    var response = StepContainer.pipeline(endpoint, filters).handle(request, context);
    System.out.println("   -> status " + response.status());
  }

  public static void main(String[] args) {
    run("filters A, B around the endpoint:", List.of(tracing("A"), tracing("B")));
    run("filter B answers without calling next:", List.of(tracing("A"), refusing("B")));
  }
}
