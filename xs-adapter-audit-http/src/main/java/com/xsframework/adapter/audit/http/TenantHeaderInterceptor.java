package com.xsframework.adapter.audit.http;

import com.xsframework.common.TenantContext;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Propagates the active tenant to the console service via the same header
 * TenantContextFilter understands. No implicit ThreadLocal inheritance: the caller
 * (business transaction or outbox relay) must have an active tenant context.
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
        return execution.execute(request, body);
    }
}
