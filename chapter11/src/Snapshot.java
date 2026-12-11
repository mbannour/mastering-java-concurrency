 record Snapshot(long version, String name,
     boolean maintenance, Set<String> features) {
   Snapshot {
     if (version < 1 || name == null || name.isBlank())
         throw new IllegalArgumentException("invalid config");
     features = Set.copyOf(features);
   }
   String describe() {
     return version + ":" + name + ":" + maintenance + ":"
         + String.join(",", new java.util.TreeSet<>(features));
   }
 }
