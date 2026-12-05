package eu.snaketech.faktur4j.benchmarks;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;

/**
 * Runs one task with one library a few times in this JVM and reports what the JVM holds
 * afterwards. {@link MemoryRunner} starts it in a JVM of its own, with the heap it wants to try.
 *
 * <p>Arguments: the task, the library, the number of invoice lines and the number of calls. The
 * exit code tells how it went: {@link #OK}, or {@link #OUT_OF_MEMORY} if the heap was too small.
 */
public final class MemoryProbe {

    /** The exit code of a run that finished. */
    static final int OK = 0;

    /** The exit code of a run that ran out of heap. */
    static final int OUT_OF_MEMORY = 3;

    /** Starts the line of output that carries the measurements. */
    static final String RESULT_PREFIX = "MEMORY-PROBE ";

    private MemoryProbe() {
    }

    /**
     * Runs the task.
     *
     * @param args the task, the library, the number of lines and the number of calls
     */
    public static void main(String[] args) {
        int exit;
        try {
            Task.Call call = Task.valueOf(args[0]).prepare(Task.Library.valueOf(args[1]), Integer.parseInt(args[2]));
            int calls = Integer.parseInt(args[3]);
            for (int i = 0; i < calls; i++) {
                if (call.run() == null) {
                    throw new IllegalStateException("The task returned nothing.");
                }
            }
            System.out.println(RESULT_PREFIX + heapInUseAfterCollection() + " " + nonHeapInUse() + " "
                    + ManagementFactory.getClassLoadingMXBean().getLoadedClassCount());
            exit = OK;
        } catch (OutOfMemoryError e) {
            exit = OUT_OF_MEMORY;
        } catch (Exception e) {
            // Some libraries wrap the error of a heap that is too small.
            exit = causedByOutOfMemory(e) ? OUT_OF_MEMORY : 1;
            if (exit == 1) {
                e.printStackTrace();
            }
        }
        // Not a normal return: a library may have left threads behind that keep the JVM alive.
        Runtime.getRuntime().halt(exit);
    }

    /** The heap that is still reachable: what the libraries keep, and the prepared input. */
    private static long heapInUseAfterCollection() {
        long used = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            System.gc();
            used = Math.min(used, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        }
        return used;
    }

    /** Class metadata and compiled code: memory outside the heap that grows with the code that ran. */
    private static long nonHeapInUse() {
        long used = 0;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.NON_HEAP) {
                used += pool.getUsage().getUsed();
            }
        }
        return used;
    }

    private static boolean causedByOutOfMemory(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof OutOfMemoryError) {
                return true;
            }
        }
        return false;
    }
}
