// INTEGRATION: placeholder so that Part I's Router compiles on its own. Part III
// (Chapter 10, Listings 10.3 and 10.4) replaces this file with the real RequestMetrics.
final class RequestMetrics {
  HttpResponse track(Router.Handler handler, HttpRequest request) {
    return handler.handle(request);
  }
}
