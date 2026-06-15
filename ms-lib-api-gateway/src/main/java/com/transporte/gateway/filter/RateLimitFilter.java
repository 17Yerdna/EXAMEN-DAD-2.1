package com.transporte.gateway.filter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Filtro de Rate Limiting basado en Token Bucket (Bucket4j).
 * Implementa WebFilter para integrarse con Spring Security WebFlux.
 *
 * - 20 requests por segundo por IP
 * - Headers de feedback al cliente: X-Rate-Limit-*
 * - In-memory (single-node)
 */
@Component
public class RateLimitFilter implements WebFilter {

    private final Map<String, Bucket> bucketCache = new ConcurrentHashMap<>();
    private static final int CAPACITY = 20;
    private static final Duration PERIOD = Duration.ofSeconds(1);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String clientIp = getClientIp(exchange);
        Bucket bucket = bucketCache.computeIfAbsent(clientIp, k -> createNewBucket());

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            // Request permitido - agregar headers informativos
            exchange.getResponse().getHeaders().add("X-Rate-Limit-Limit", String.valueOf(CAPACITY));
            exchange.getResponse().getHeaders().add("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
            return chain.filter(exchange);
        } else {
            // Rate limit excedido
            long waitTimeSeconds = probe.getNanosToWaitForRefill() / 1_000_000_000L;
            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            response.getHeaders().add("X-Rate-Limit-Limit", String.valueOf(CAPACITY));
            response.getHeaders().add("X-Rate-Limit-Remaining", "0");
            response.getHeaders().add("X-Rate-Limit-Reset", String.valueOf(waitTimeSeconds));
            response.getHeaders().add("Retry-After", String.valueOf(waitTimeSeconds));
            return response.setComplete();
        }
    }

    /**
     * Crea un nuevo bucket con límite de 20 tokens por segundo.
     */
    private Bucket createNewBucket() {
        Bandwidth limit = Bandwidth.builder()
            .capacity(CAPACITY)
            .refillIntervally(CAPACITY, PERIOD)
            .build();
        return Bucket.builder().addLimit(limit).build();
    }

    /**
     * Obtiene la IP del cliente considerando headers X-Forwarded-For.
     */
    private String getClientIp(ServerWebExchange exchange) {
        var request = exchange.getRequest();
        String xForwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        var remoteAddress = request.getRemoteAddress();
        return remoteAddress != null ? remoteAddress.getAddress().getHostAddress() : "unknown";
    }
}
