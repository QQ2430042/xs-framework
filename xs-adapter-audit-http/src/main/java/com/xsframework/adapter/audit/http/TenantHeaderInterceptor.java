package com.xsframework.adapter.audit.http;

import com.xsframework.common.ServiceTokenSupplier;
import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Propagates the active tenant, trace id and (in production) a signed service token to the
 * console service (ADR 0013 / ADR 0015). No implicit ThreadLocal inheritance: the caller
 * (business transaction or outbox relay) must have active contexts.
 *
 * <p>The {@link ServiceTokenSupplier} is optional. In dev header mode no supplier is wired,
 * so outbound calls carry only {@code X-Tenant-Id} / {@code X-Trace-Id}; in production the
 * auto-configuration supplies the issuer so the control plane's JWT filter accepts the call
 * even when it originates from a scheduled relay with no inbound user JWT.</p>
 */
public class TenantHeaderInterceptor implements ClientHttpRequestInterceptor {

    public static final String TENANT_HEADER = "X-Tenant-Id";
    private static final String BEARER_PREFIX = "Bearer ";

    private final ServiceTokenSupplier serviceTokenSupplier;

    /** Dev/header mode: no M2M token. Kept for backward compatibility and tests. */
    public TenantHeaderInterceptor() {
        this(null);
    }

    public TenantHeaderInterceptor(ServiceTokenSupplier serviceTokenSupplier) {
        this.serviceTokenSupplier = serviceTokenSupplier;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String tenantId = TenantContext.get();
        if (tenantId != null && !tenantId.isBlank()) {
            request.getHeaders().set(TENANT_HEADER, tenantId);
            if (serviceTokenSupplier != null) {
                String token = serviceTokenSupplier.issue(tenantId);
                if (token != null && !token.isBlank()) {
                    request.getHeaders().set(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + token);
                }
            }
        }
        String traceId = TraceContext.current();
        if (traceId != null && !traceId.isBlank()) {
            request.getHeaders().set(TraceContext.TRACE_HEADER, traceId);
        }
        return execution.execute(request, body);
    }
}
