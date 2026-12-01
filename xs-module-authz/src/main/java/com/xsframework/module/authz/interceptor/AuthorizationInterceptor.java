package com.xsframework.module.authz.interceptor;

import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.RequirePermission;
import com.xsframework.common.AuthPrincipal;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.TraceContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Enforces @RequirePermission when a verified principal is present (production JWT mode).
 * Header-only dev mode has no principal, so annotated endpoints stay open — matching the
 * "prod-only identity" caliber of ADR 0009 and the deny-by-default scope of ADR 0010.
 */
@Component
public class AuthorizationInterceptor implements HandlerInterceptor {

    private final AuthzPort authzPort;

    public AuthorizationInterceptor(AuthzPort authzPort) {
        this.authzPort = authzPort;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequirePermission required = handlerMethod.getMethodAnnotation(RequirePermission.class);
        if (required == null) {
            required = handlerMethod.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (required == null) {
            return true;
        }

        Object attribute = request.getAttribute(AuthPrincipal.REQUEST_ATTRIBUTE);
        if (!(attribute instanceof AuthPrincipal.Value principal)) {
            // No verified identity (dev header mode): authorization not enforced.
            return true;
        }

        if (authzPort.hasPermission(principal.subject(), principal.tenantId(), required.value())) {
            return true;
        }

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ErrorCode errorCode = ErrorCode.FORBIDDEN;
        // The trace id is either a sanitized inbound value or a generated hex id,
        // so it is safe to embed without further escaping.
        String traceId = TraceContext.current();
        String body = "{\"code\":\"" + errorCode.code()
                + "\",\"message\":\"" + errorCode.message()
                + "\",\"data\":null,\"traceId\":"
                + (traceId == null ? "null" : "\"" + traceId + "\"") + "}";
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        return false;
    }
}
