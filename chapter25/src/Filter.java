interface Filter {
  HttpResponse handle(HttpRequest r, Context c, Endpoint next);
}
