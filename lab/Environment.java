import java.lang.management.ManagementFactory;

public class Environment {
    public static void main(String[] args) {
        Runtime rt = Runtime.getRuntime();
        System.out.println("available_processors=" + rt.availableProcessors());
        System.out.println("max_heap_bytes=" + rt.maxMemory());
        System.out.println("java_version=" + System.getProperty("java.runtime.version"));
        System.out.println("java_vendor=" + System.getProperty("java.vendor"));
        System.out.println("os_arch=" + System.getProperty("os.arch"));
        System.out.println("jvm_args=" + ManagementFactory.getRuntimeMXBean().getInputArguments());
    }
}
