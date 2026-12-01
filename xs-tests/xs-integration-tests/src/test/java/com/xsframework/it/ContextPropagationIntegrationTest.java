package com.xsframework.it;

import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * ADR 0013: both remote adapters must propagate the active trace id alongside the
 * tenant, otherwise a split deployment loses the correlation id at the HTTP boundary.
 */
class ContextPropagationIntegrationTest {

    private static final ClientHttpRequestExecution NOOP = (request, body) ->
            new MockClientHttpResponse("{}".getBytes(StandardCharsets.UTF_8), HttpStatus.OK);

    private static MockClientHttpRequest request() {
        return new MockClientHttpRequest(HttpMethod.POST, URI.create("http://127.0.0.1/api/v1/audit-events"));
    }

    @Test
    void userAdapterPropagatesTenantAndTrace() throws Exception {
        MockClientHttpRequest req = request();
        TenantContext.set("tenant-a");
        TraceContext.set("trace-a");
        try {
            new com.xsframework.adapter.user.http.TenantHeaderInterceptor().intercept(req, new byte[0], NOOP);
        } finally {
            TenantContext.clear();
            TraceContext.clear();
        }
        assertEquals("tenant-a", req.getHeaders().getFirst("X-Tenant-Id"));
        assertEquals("trace-a", req.getHeaders().getFirst(TraceContext.TRACE_HEADER));
    }

    @Test
    void auditAdapterPropagatesTenantAndTrace() throws Exception {
        MockClientHttpRequest req = request();
        TenantContext.set("tenant-b");
        TraceContext.set("trace-b");
        try {
            new com.xsframework.adapter.audit.http.TenantHeaderInterceptor().intercept(req, new byte[0], NOOP);
        } finally {
            TenantContext.clear();
            TraceContext.clear();
        }
        assertEquals("tenant-b", req.getHeaders().getFirst("X-Tenant-Id"));
        assertEquals("trace-b", req.getHeaders().getFirst(TraceContext.TRACE_HEADER));
    }

    @Test
    void omitsHeadersWhenContextsAreEmpty() throws Exception {
        MockClientHttpRequest req = request();
        new com.xsframework.adapter.audit.http.TenantHeaderInterceptor().intercept(req, new byte[0], NOOP);
        assertNull(req.getHeaders().getFirst("X-Tenant-Id"));
        assertNull(req.getHeaders().getFirst(TraceContext.TRACE_HEADER));
    }

    @Test
    void relayCallKeepsBothContextsAndRestoresTrace() {
        TenantContext.set("tenant-relay");
        try {
            TraceContext.call("trace-relay", () -> {
                assertEquals("tenant-relay", TenantContext.get());
                assertEquals("trace-relay", TraceContext.current());
                return null;
            });
            assertEquals("tenant-relay", TenantContext.get());
            assertNull(TraceContext.current());
        } finally {
            TenantContext.clear();
        }
    }
}
