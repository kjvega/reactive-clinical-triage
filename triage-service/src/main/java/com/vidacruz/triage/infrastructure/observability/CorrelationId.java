package com.vidacruz.triage.infrastructure.observability;

import io.micrometer.context.ContextRegistry;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * Identifies everything caused by one request, across threads and services. It travels in the Reactor
 * context, and Reactor copies it to the logging context of each thread.
 */
public final class CorrelationId {

    public static final String KEY = "correlationId";

    static final String HTTP_HEADER = "X-Correlation-Id";

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private CorrelationId() {
    }

    static void propagateToLogs() {
        ContextRegistry.getInstance().registerThreadLocalAccessor(
                KEY, () -> MDC.get(KEY), value -> MDC.put(KEY, value), () -> MDC.remove(KEY));
    }

    public static String create() {
        return UUID.randomUUID().toString();
    }

    /** Does not trust a received value, because it ends up in the logs. */
    static String acceptOrCreate(String received) {
        return received != null && VALID.matcher(received).matches() ? received : create();
    }
}
