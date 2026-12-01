package com.xsframework.common;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Zero-dependency trace context (ADR 0013). Kept free of SLF4J so {@code xs-common-core}
 * stays framework-free: {@code xs-starter-web} bridges it into MDC, and remote adapters
 * read it without pulling a logging implementation onto their classpath.
 *
 * <p>Async consumers must open the context explicitly via {@link #call(String, Supplier)};
 * ThreadLocal values are never inherited implicitly, matching {@link TenantContext}.</p>
 */
public final class TraceContext {

    /** Inbound/outbound HTTP header carrying the trace id. */
    public static final String TRACE_HEADER = "X-Trace-Id";

    /** SLF4J MDC key used by the logging pattern. */
    public static final String MDC_KEY = "traceId";

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TraceContext() {
    }

    /** Generate a 32-character lowercase hex trace id. */
    public static String generate() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * Accept only bounded, safe inbound ids. A client-supplied header is untrusted:
     * rejecting control characters and excessive length prevents log forging and
     * header-injection into downstream services. Returns null when the value is unusable.
     */
    public static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!allowed) {
                return null;
            }
        }
        return trimmed;
    }

    public static void set(String traceId) {
        CURRENT.set(traceId);
    }

    public static String current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }

    /** Open an explicit trace context for batch jobs / async consumers. Restores the previous value. */
    public static <T> T call(String traceId, Supplier<T> body) {
        String previous = CURRENT.get();
        try {
            CURRENT.set(traceId);
            return body.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
