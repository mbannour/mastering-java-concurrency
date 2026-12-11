 final class Escaping {
   static volatile Escaping current;
   final int limit;
   Escaping() {
     current = this;
     limit = 64;
   }
 }
