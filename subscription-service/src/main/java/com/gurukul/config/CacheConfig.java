package com.gurukul.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.time.Duration;

/**
 * Configures Redis-backed Spring Cache for product catalog and company entitlement lookups
 * with a fail-open error handler so Redis outages fall back transparently to PostgreSQL.
 */
@Slf4j
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    @Bean
    @ConditionalOnBean(RedisConnectionFactory.class)
    public RedisCacheManagerBuilderCustomizer redisCacheManagerBuilderCustomizer() {
        RedisCacheConfiguration baseConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(5))
                .disableCachingNullValues();

        return builder -> builder
                .cacheDefaults(baseConfig)
                .withCacheConfiguration("products:active", baseConfig.entryTtl(Duration.ofMinutes(10)))
                .withCacheConfiguration("products:all", baseConfig.entryTtl(Duration.ofMinutes(10)))
                .withCacheConfiguration("subscriptions:companyActive", baseConfig.entryTtl(Duration.ofMinutes(5)))
                .withCacheConfiguration("subscriptions:companyList", baseConfig.entryTtl(Duration.ofMinutes(5)));
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException ex, Cache cache, Object key) {
                log.warn("REDIS_CACHE_GET_ERROR cache={} key={} reason={}", cache.getName(), key, ex.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException ex, Cache cache, Object key, Object value) {
                log.warn("REDIS_CACHE_PUT_ERROR cache={} key={} reason={}", cache.getName(), key, ex.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException ex, Cache cache, Object key) {
                log.warn("REDIS_CACHE_EVICT_ERROR cache={} key={} reason={}", cache.getName(), key, ex.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException ex, Cache cache) {
                log.warn("REDIS_CACHE_CLEAR_ERROR cache={} reason={}", cache.getName(), ex.getMessage());
            }
        };
    }
}
