package com.xsframework.starter.web;

import com.xsframework.common.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Establishes a trace id for every request (ADR 0013): reuse a safe inbound
 * {@code X-Trace-Id}, otherwise generate one; bridge it into SLF4J MDC and echo it
 * back on the response so callers can correlate logs across services.
 *
 * <p>Runs at {@link Ordered#HIGHEST_PRECEDENCE} so tenant resolution, audit logging
 * and exception handling all see the MDC value. The MDC and {@link TraceContext}
 * are always restored in {@code finally}, which keeps pooled request threads clean.</p>
 */
public class TraceIdFilter extends OncePerRequestFilter implements Ordered {

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String inbound = TraceContext.sanitize(request.getHeader(TraceContext.TRACE_HEADER));
        String traceId = inbound != null ? inbound : TraceContext.generate();

        String previousTrace = TraceContext.current();
        String previousMdc = MDC.get(TraceContext.MDC_KEY);
        TraceContext.set(traceId);
        MDC.put(TraceContext.MDC_KEY, traceId);
        response.setHeader(TraceContext.TRACE_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (previousMdc == null) {
                MDC.remove(TraceContext.MDC_KEY);
            } else {
                MDC.put(TraceContext.MDC_KEY, previousMdc);
            }
            if (previousTrace == null) {
                TraceContext.clear();
            } else {
                TraceContext.set(previousTrace);
            }
        }
    }
}
