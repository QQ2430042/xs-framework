package com.xsframework.it;

import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.TenantContext;
import com.xsframework.starter.cache.CacheAutoConfiguration;
import com.xsframework.starter.cache.TenantAwareKeyGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * W04 cache-path isolation (ADR 0017): verifies that the tenant-aware key generator
 * prevents one tenant from reading another tenant's cached value.
 *
 * <p>Uses {@link ApplicationContextRunner} with only {@link CacheAutoConfiguration},
 * so no assembly profile / application.yml leaks in and the assertions reflect the
 * starter in isolation. The {@code @Cacheable} method deliberately omits {@code key}
 * so the infrastructure default {@link TenantAwareKeyGenerator} is exercised.
 */
class TenantCacheIsolationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CacheAutoConfiguration.class))
            .withUserConfiguration(CacheableServiceConfig.class);

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void cachingIsOffUnlessExplicitlyEnabled() {
        runner.run(ctx -> assertFalse(ctx.containsBean("cacheManager"),
                "cacheManager must not be registered when xs.cache.enabled is absent"));
    }

    @Test
    void enablingRegistersCaffeineCacheManager() {
        runner.withPropertyValues("xs.cache.enabled=true").run(ctx -> {
            Object cm = ctx.getBean("cacheManager");
            assertTrue(cm instanceof org.springframework.cache.caffeine.CaffeineCacheManager,
                    "cacheManager must be Caffeine-backed when caching is enabled");
        });
    }

    @Test
    void sameTenantWithSameArgumentHitsCache() {
        runner.withPropertyValues("xs.cache.enabled=true").run(ctx -> {
            CountingService svc = ctx.getBean(CountingService.class);
            TenantContext.set("tenant-a");
            int first = svc.value("shared-key");
            int second = svc.value("shared-key");
            assertEquals(first, second, "second call within same tenant must be served from cache");
            assertEquals(1, svc.invocationCount(),
                    "underlying method must run once for a repeated key in the same tenant");
        });
    }

    @Test
    void differentTenantsWithSameArgumentNeverShareCachedValue() {
        runner.withPropertyValues("xs.cache.enabled=true").run(ctx -> {
            CountingService svc = ctx.getBean(CountingService.class);
            TenantContext.set("tenant-a");
            int a = svc.value("shared-key");
            TenantContext.set("tenant-b");
            int b = svc.value("shared-key");
            assertNotEquals(a, b,
                    "tenant-b must recompute, not read tenant-a's cached entry (W04 cache path)");
            assertEquals(2, svc.invocationCount());
        });
    }

    @Test
    void switchingBackToOriginalTenantFindsItsOwnCachedValue() {
        runner.withPropertyValues("xs.cache.enabled=true").run(ctx -> {
            CountingService svc = ctx.getBean(CountingService.class);
            TenantContext.set("tenant-a");
            int a1 = svc.value("shared-key");
            TenantContext.set("tenant-b");
            svc.value("shared-key");
            TenantContext.set("tenant-a");
            int a2 = svc.value("shared-key");
            assertEquals(a1, a2, "tenant-a must still see its own cached entry after a tenant switch");
            assertEquals(2, svc.invocationCount(), "only two distinct computations across two tenants");
        });
    }

    @Test
    void missingTenantContextFailsFastWithTenantRequired() {
        runner.withPropertyValues("xs.cache.enabled=true").run(ctx -> {
            CountingService svc = ctx.getBean(CountingService.class);
            TenantContext.clear();
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> svc.value("any-key"),
                    "cacheable call without tenant must fail fast, never use a global key");
            assertEquals(ErrorCode.TENANT_REQUIRED, ex.errorCode());
        });
    }

    @Configuration
    static class CacheableServiceConfig {
        @Bean
        CountingService countingService() {
            return new CountingService();
        }
    }

    static class CountingService {
        private final AtomicInteger counter = new AtomicInteger();

        @Cacheable(cacheNames = "default")
        public int value(String argument) {
            return counter.incrementAndGet();
        }

        public int invocationCount() {
            return counter.get();
        }
    }
}
