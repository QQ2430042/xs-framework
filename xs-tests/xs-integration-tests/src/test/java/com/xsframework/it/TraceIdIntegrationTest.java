package com.xsframework.it;

import com.jayway.jsonpath.JsonPath;
import com.xsframework.app.monolith.MonolithApplication;
import com.xsframework.common.TraceContext;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR 0013: every response carries the trace id of the active request context,
 * the id is echoed as a response header, inbound ids are validated, and pooled
 * request threads are left clean.
 */
@SpringBootTest(
        classes = MonolithApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_trace_id;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        }
)
@AutoConfigureMockMvc
class TraceIdIntegrationTest {

    private static final String HEX_32 = "[0-9a-f]{32}";

    @Autowired
    private MockMvc mockMvc;

    private MvcResult listTenants(String traceHeader) throws Exception {
        var builder = get("/api/v1/tenants");
        if (traceHeader != null) {
            builder = builder.header(TraceContext.TRACE_HEADER, traceHeader);
        }
        return mockMvc.perform(builder).andExpect(status().isOk()).andReturn();
    }

    private static String bodyTrace(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.traceId");
    }

    @Test
    void generatesTraceIdAndEchoesItAsResponseHeader() throws Exception {
        MvcResult result = listTenants(null);
        String traceId = bodyTrace(result);
        assertTrue(traceId.matches(HEX_32), "generated trace id must be 32 lowercase hex chars: " + traceId);
        assertEquals(traceId, result.getResponse().getHeader(TraceContext.TRACE_HEADER));
    }

    @Test
    void reusesSafeInboundTraceId() throws Exception {
        mockMvc.perform(get("/api/v1/tenants").header(TraceContext.TRACE_HEADER, "client-trace_001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.traceId").value("client-trace_001"))
                .andExpect(header().string(TraceContext.TRACE_HEADER, "client-trace_001"));
    }

    @Test
    void businessFailureAlsoCarriesTraceId() throws Exception {
        mockMvc.perform(get("/api/v1/orders/00000000-0000-0000-0000-000000000000")
                        .header("X-Tenant-Id", "trace-tenant")
                        .header(TraceContext.TRACE_HEADER, "trace-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").value("trace-404"))
                .andExpect(header().string(TraceContext.TRACE_HEADER, "trace-404"));
    }

    @Test
    void unsafeInboundTraceIdIsReplaced() throws Exception {
        // Spaces / control characters could forge log lines or inject downstream headers.
        MvcResult result = listTenants("bad value with spaces");
        assertTrue(bodyTrace(result).matches(HEX_32));
        assertEquals(bodyTrace(result), result.getResponse().getHeader(TraceContext.TRACE_HEADER));
    }

    @Test
    void overlongInboundTraceIdIsReplaced() throws Exception {
        MvcResult result = listTenants("a".repeat(100));
        assertTrue(bodyTrace(result).matches(HEX_32));
    }

    @Test
    void distinctRequestsGetDistinctTraceIds() throws Exception {
        assertNotEquals(bodyTrace(listTenants(null)), bodyTrace(listTenants(null)));
    }

    @Test
    void contextAndMdcAreClearedAfterRequest() throws Exception {
        listTenants("cleanup-trace");
        assertNull(TraceContext.current(), "ThreadLocal must not leak onto a pooled request thread");
        assertNull(MDC.get(TraceContext.MDC_KEY), "MDC must not leak onto a pooled request thread");
    }

    @Test
    void sanitizeAcceptsOnlyBoundedSafeValues() {
        assertEquals("Abc_123-x", TraceContext.sanitize("  Abc_123-x  "));
        assertNull(TraceContext.sanitize(null));
        assertNull(TraceContext.sanitize(""));
        assertNull(TraceContext.sanitize("has space"));
        assertNull(TraceContext.sanitize("line\nbreak"));
        assertNull(TraceContext.sanitize("a".repeat(65)));
    }

    @Test
    void callRestoresPreviousContext() {
        TraceContext.set("outer");
        try {
            String inner = TraceContext.call("inner", () -> {
                assertEquals("inner", TraceContext.current());
                return "done";
            });
            assertEquals("done", inner);
            assertEquals("outer", TraceContext.current());
        } finally {
            TraceContext.clear();
        }
        assertNull(TraceContext.current());
    }
}
