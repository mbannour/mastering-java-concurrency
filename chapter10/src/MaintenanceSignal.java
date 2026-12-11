  final class MaintenanceSignal {
    private volatile boolean enabled;
    void set(boolean value) { enabled = value; }
    boolean enabled() { return enabled; }
  }
