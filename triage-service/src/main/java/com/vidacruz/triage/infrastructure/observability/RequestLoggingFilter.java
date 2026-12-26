package com.vidacruz.triage.infrastructure.observability;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Asigna a cada petición un identificador de correlación y registra su resultado. Va primero para incluir también
 * las rechazadas.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLoggingFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    static {
        CorrelationId.propagateToLogs();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (exchange.getRequest().getPath().value().startsWith("/actuator")) {
            return chain.filter(exchange);
        }
        var correlationId = CorrelationId.acceptOrCreate(
                exchange.getRequest().getHeaders().getFirst(CorrelationId.HTTP_HEADER));
        var start = System.nanoTime();
        exchange.getResponse().getHeaders().set(CorrelationId.HTTP_HEADER, correlationId);
        exchange.getResponse().beforeCommit(() -> Mono.fromRunnable(() -> logResult(exchange, correlationId, start)));
        return chain.filter(exchange).contextWrite(context -> context.put(CorrelationId.KEY, correlationId));
    }

    private static void logResult(ServerWebExchange exchange, String correlationId, long start) {
        try (var ignored = MDC.putCloseable(CorrelationId.KEY, correlationId)) {
            log.info("{} {} -> {} in {} ms",
                    exchange.getRequest().getMethod(),
                    exchange.getRequest().getPath(),
                    exchange.getResponse().getStatusCode(),
                    Duration.ofNanos(System.nanoTime() - start).toMillis());
        }
    }
}
