package com.vidacruz.triage.infrastructure.observability;

import io.micrometer.context.ContextRegistry;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * Identifica todo lo que provoca una petición, entre hilos y servicios. Viaja en el contexto de Reactor, que lo
 * copia al contexto de logs de cada hilo.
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

    /** No confía en el valor recibido, porque termina en los logs. */
    static String acceptOrCreate(String received) {
        return received != null && VALID.matcher(received).matches() ? received : create();
    }
}
