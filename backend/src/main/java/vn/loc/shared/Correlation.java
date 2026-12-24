package vn.loc.shared;

import org.slf4j.MDC;

/** The id that follows one request through logs, events and background work. */
public final class Correlation {

    public static final String HEADER = "X-Correlation-Id";
    static final String MDC_KEY = "correlationId";

    private Correlation() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }

    public static void run(String id, Runnable work) {
        String previous = current();
        set(id);
        try {
            work.run();
        } finally {
            set(previous);
        }
    }

    private static void set(String id) {
        if (id == null) {
            MDC.remove(MDC_KEY);
        } else {
            MDC.put(MDC_KEY, id);
        }
    }
}
