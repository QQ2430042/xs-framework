package com.xsframework.module.auth;

import com.xsframework.common.AuthPrincipal;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Production tenant filter: verifies the bearer JWT and establishes TenantContext
 * from the {@code tid} claim. Registered only when header trust is disabled
 * ({@code xs.tenant.allow-header=false}); in dev the starter-web TenantContextFilter
 * reads {@code X-Tenant-Id} instead. The two are mutually exclusive by configuration.
 *
 * Bootstrap endpoints (login/refresh/credentials/keys) stay header-trusted: at login
 * time no JWT exists yet, so the tenant must come from the request header. This is the
 * only sanctioned header trust in production and is documented in ADR 0009.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class JwtTenantFilter extends OncePerRequestFilter {

    public static final String BEARER_PREFIX = "Bearer ";
    private static final Logger log = LoggerFactory.getLogger(JwtTenantFilter.class);
    private static final String TENANT_HEADER = "X-Tenant-Id";

    /** Paths that must remain reachable without a JWT (identity bootstrap + docs). */
    private static final Set<String> BOOTSTRAP_EXACT = Set.of(
            // Static console assets are public (ADR 0014); every /api/v1/* endpoint
            // still requires a bearer token. The UI supplies the token on its API calls.
            "/", "/index.html", "/favicon.ico",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/credentials",
            "/api/v1/auth/keys"
    );
    private static final Set<String> BOOTSTRAP_PREFIX = Set.of(
            "/v3/api-docs", "/swagger-ui", "/error"
    );

    private final JwtSigner jwtSigner;
    private final SigningKeyProvider signingKeyProvider;

    public JwtTenantFilter(JwtSigner jwtSigner,
                           SigningKeyProvider signingKeyProvider) {
        this.jwtSigner = jwtSigner;
        this.signingKeyProvider = signingKeyProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isBootstrap(path)) {
            // Header trust is intentionally retained for identity bootstrap (ADR 0009).
            String tenantId = request.getHeader(TENANT_HEADER);
            if (tenantId != null && !tenantId.isBlank()) {
                TenantContext.set(tenantId);
            }
            try {
                filterChain.doFilter(request, response);
            } finally {
                TenantContext.clear();
            }
            return;
        }

        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)
                || authorization.length() == BEARER_PREFIX.length()) {
            writeUnauthorized(response, ErrorCode.INVALID_TOKEN, "Missing bearer access token");
            return;
        }

        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        try {
            String kid = jwtSigner.readKid(token);
            JwtSigner.Claims claims = jwtSigner.verify(token, signingKeyProvider.requireKey(kid));
            TenantContext.set(claims.tenantId());
            // Hand off the verified identity (incl. the ADR 0015 permission snapshot) to
            // authorization interceptors (ADR 0010).
            request.setAttribute(AuthPrincipal.REQUEST_ATTRIBUTE,
                    new AuthPrincipal.Value(claims.subject(), claims.tenantId(), claims.permissions()));
            try {
                filterChain.doFilter(request, response);
            } finally {
                TenantContext.clear();
            }
        } catch (RuntimeException ex) {
            ErrorCode errorCode = errorCodeOf(ex);
            log.debug("Rejected bearer token: {}", ex.getMessage());
            writeUnauthorized(response, errorCode, errorCode.message());
        }
    }

    private boolean isBootstrap(String path) {
        if (BOOTSTRAP_EXACT.contains(path)) {
            return true;
        }
        return BOOTSTRAP_PREFIX.stream().anyMatch(path::startsWith);
    }

    private ErrorCode errorCodeOf(RuntimeException ex) {
        if (ex instanceof com.xsframework.common.BusinessException be) {
            return be.errorCode();
        }
        return ErrorCode.INVALID_TOKEN;
    }

    private void writeUnauthorized(HttpServletResponse response, ErrorCode errorCode, String message)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // Manual serialization keeps module-auth free of a Jackson dependency (G03 baseline).
        String traceId = TraceContext.current();
        String body = "{\"code\":\"" + escape(errorCode.code())
                + "\",\"message\":\"" + escape(message)
                + "\",\"data\":null,\"traceId\":"
                + (traceId == null ? "null" : "\"" + escape(traceId) + "\"") + "}";
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
