package com.xsframework.adapter.audit.http;

import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Propagates the active tenant and trace id to the console service via the headers
 * TenantContextFilter / TraceIdFilter understand (ADR 0013). No implicit ThreadLocal
 * inheritance: the caller (business transaction or outbox relay) must have active contexts.
 */
public class TenantHeaderInterceptor implements ClientHttpRequestInterceptor {

    public static final String TENANT_HEADER = "X-Tenant-Id";

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String tenantId = TenantContext.get();
        if (tenantId != null && !tenantId.isBlank()) {
            request.getHeaders().set(TENANT_HEADER, tenantId);
        }
        String traceId = TraceContext.current();
        if (traceId != null && !traceId.isBlank()) {
            request.getHeaders().set(TraceContext.TRACE_HEADER, traceId);
        }
        return execution.execute(request, body);
    }
}
