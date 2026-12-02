package com.xsframework.starter.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.context.annotation.Bean;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Auto configuration for tenant-aware caching (ADR 0017).
 *
 * <p>Activated only when {@code xs.cache.enabled=true} (default off), so adding this
 * starter to an assembly does not silently turn on caching. When enabled:
 * <ul>
 *   <li>a bounded, expiring {@link CaffeineCacheManager} is registered;</li>
 *   <li>the infrastructure default {@link KeyGenerator} is replaced by
 *       {@link TenantAwareKeyGenerator} via {@link CachingConfigurer}, so every
 *       {@code @Cacheable} is tenant-scoped without per-method configuration.</li>
 * </ul>
 *
 * <p>Implementing {@link CachingConfigurer} is deliberate: Spring Cache otherwise
 * installs its own {@code SimpleKeyGenerator}, which would ignore the tenant and leak
 * entries across tenants.
 */
@AutoConfiguration
@EnableCaching
@ConditionalOnProperty(prefix = "xs.cache", name = "enabled", havingValue = "true")
public class CacheAutoConfiguration implements CachingConfigurer {

    public static final int DEFAULT_MAXIMUM_SIZE = 10_000;
    public static final long DEFAULT_EXPIRE_SECONDS = 300L;

    @Override
    public KeyGenerator keyGenerator() {
        return new TenantAwareKeyGenerator();
    }

    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager("default");
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(DEFAULT_MAXIMUM_SIZE)
                .expireAfterWrite(DEFAULT_EXPIRE_SECONDS, TimeUnit.SECONDS));
        return manager;
    }
}
