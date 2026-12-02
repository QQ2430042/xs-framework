package com.xsframework.starter.cache;

import com.xsframework.common.TenantContext;
import org.springframework.cache.interceptor.KeyGenerator;

import java.lang.reflect.Method;

/**
 * Cache key generator that namespaces every cache entry by the current tenant.
 *
 * <p>The generated key is {@code tenantId|SimpleKey[args...]}. Two tenants calling the
 * same cacheable method with identical arguments therefore never share an entry — this
 * closes the cache path of the W04 tenant-isolation matrix (ADR 0017).
 *
 * <p>When no tenant is present in {@link TenantContext}, {@link TenantContext#require()}
 * throws {@code TENANT_REQUIRED}: there is deliberately no global/sentinel fallback,
 * because a null-tenant cache entry would be readable by every tenant (a cross-tenant
 * leak). Callers that legitimately have no request tenant (e.g. the outbox relay
 * discovery step) must not use {@code @Cacheable} methods.
 */
public class TenantAwareKeyGenerator implements KeyGenerator {

    public static final String KEY_SEPARATOR = "|";

    @Override
    public Object generate(Object target, Method method, Object... params) {
        String tenantId = TenantContext.require();
        return tenantId + KEY_SEPARATOR + simpleKey(params);
    }

    private String simpleKey(Object... params) {
        if (params == null || params.length == 0) {
            return "SimpleKey[]";
        }
        if (params.length == 1) {
            return "SimpleKey[" + String.valueOf(params[0]) + "]";
        }
        StringBuilder sb = new StringBuilder("SimpleKey[");
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(String.valueOf(params[i]));
        }
        return sb.append(']').toString();
    }
}
