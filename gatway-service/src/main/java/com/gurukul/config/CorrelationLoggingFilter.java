package com.gurukul.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class CorrelationLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(CorrelationLoggingFilter.class);
    public static final String CORRELATION_HEADER = "X-Correlation-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startNanos = System.nanoTime();
        String existing = exchange.getRequest().getHeaders().getFirst(CORRELATION_HEADER);
        String correlationId = (existing != null && !existing.isBlank())
                ? existing.trim()
                : UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .header(CORRELATION_HEADER, correlationId)
                .build();
        exchange.getResponse().getHeaders().set(CORRELATION_HEADER, correlationId);

        String method = mutatedRequest.getMethod().name();
        String path = mutatedRequest.getURI().getPath();
        String companyCtx = mutatedRequest.getHeaders().getFirst("X-Company-Context");
        String accessCtx = mutatedRequest.getHeaders().getFirst("X-Access-Context");

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .doFinally(signalType -> {
                    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
                    var statusCode = exchange.getResponse().getStatusCode();
                    int status = statusCode != null ? statusCode.value() : 0;
                    log.info("[corrId={}] {} {} -> {} ({} ms) companyCtx={} accessCtx={}",
                            correlationId, method, path, status, elapsedMs,
                            companyCtx != null ? companyCtx : "-",
                            accessCtx != null ? accessCtx : "-");
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
