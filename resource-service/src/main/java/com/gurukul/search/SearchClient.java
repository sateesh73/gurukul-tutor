package com.gurukul.search;

import com.gurukul.util.CorrelationUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
class SearchClient {

    private final RestClient restClient;
    private final boolean enabled;
    private final String apiKey;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    SearchClient(
            @Value("${app.meilisearch.enabled:false}") boolean enabled,
            @Value("${app.meilisearch.base-url:http://localhost:7700}") String baseUrl,
            @Value("${app.meilisearch.api-key:}") String apiKey,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.enabled = enabled;
        this.apiKey = apiKey;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    boolean isEnabled() {
        return enabled;
    }

    void indexDocument(String indexName, Map<String, Object> doc) {
        if (!enabled) return;
        runWithBreaker(() -> {
            var spec = restClient.post()
                    .uri("/indexes/{index}/documents", indexName)
                    .contentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(apiKey)) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
            }
            spec.body(List.of(doc)).retrieve().toBodilessEntity();
            return Optional.empty();
        }, "indexDocument:" + indexName);
    }

    void deleteDocument(String indexName, String docId) {
        if (!enabled || !StringUtils.hasText(docId)) return;
        runWithBreaker(() -> {
            var spec = restClient.delete()
                    .uri("/indexes/{index}/documents/{id}", indexName, docId);
            if (StringUtils.hasText(apiKey)) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
            }
            spec.retrieve().toBodilessEntity();
            return Optional.empty();
        }, "deleteDocument:" + indexName);
    }

    @SuppressWarnings("unchecked")
    Optional<List<Map<String, Object>>> searchIndex(String indexName, String query, int limit) {
        if (!enabled) return Optional.empty();
        return runWithBreaker(() -> {
            var spec = restClient.post()
                    .uri("/indexes/{index}/search", indexName)
                    .contentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(apiKey)) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
            }
            Map<String, Object> resp = spec
                    .body(Map.of("q", query, "limit", limit))
                    .retrieve()
                    .body(Map.class);
            if (resp != null && resp.get("hits") instanceof List<?> hits) {
                return Optional.of((List<Map<String, Object>>) (List<?>) hits);
            }
            return Optional.empty();
        }, "searchIndex:" + indexName);
    }

    private <T> Optional<T> runWithBreaker(java.util.function.Supplier<Optional<T>> call, String op) {
        String corrId = CorrelationUtils.currentOrNone();
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] MEILISEARCH_UNAVAILABLE op={} reason={}", corrId, op, ex.getMessage());
                return Optional.empty();
            }
        }
        return circuitBreakerFactory.create("meilisearch").run(
                call::get,
                throwable -> {
                    log.warn("[corrId={}] MEILISEARCH_CIRCUIT_FALLBACK op={} reason={}", corrId, op, throwable.getMessage());
                    return Optional.empty();
                }
        );
    }
}
