package com.xsframework.it;

import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import com.xsframework.module.auth.ServiceTokenIssuer;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADR 0015 — M2M service tokens: production adapters add a signed Authorization header;
 * dev/header mode (no supplier) stays header-only; issued tokens are minimal-privilege.
 */
class ServiceTokenPropagationTest {

    private static final String KEYS = "svc-kid=c2VjcmV0LWZvci10ZXN0LW9ubHktMzItYnl0ZXM=";
    private static final ClientHttpRequestExecution NOOP = (request, body) ->
            new MockClientHttpResponse("{}".getBytes(StandardCharsets.UTF_8), HttpStatus.OK);

    private static MockClientHttpRequest request() {
        return new MockClientHttpRequest(HttpMethod.POST, URI.create("http://127.0.0.1/api/v1/audit-events"));
    }

    private ServiceTokenIssuer issuer(long ttlSeconds) {
        return new ServiceTokenIssuer(new JwtSigner(), new SigningKeyProvider(KEYS), "svc:order", ttlSeconds);
    }

    @Test
    void auditAdapterAddsBearerTokenInProduction() throws Exception {
        ServiceTokenIssuer issuer = issuer(60);
        MockClientHttpRequest req = request();
        TenantContext.set("tenant-m2m");
        TraceContext.set("trace-m2m");
        try {
            new com.xsframework.adapter.audit.http.TenantHeaderInterceptor(issuer)
                    .intercept(req, new byte[0], NOOP);
        } finally {
            TenantContext.clear();
            TraceContext.clear();
        }
        assertEquals("tenant-m2m", req.getHeaders().getFirst("X-Tenant-Id"));
        assertEquals("trace-m2m", req.getHeaders().getFirst(TraceContext.TRACE_HEADER));
        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        assertTrue(auth != null && auth.startsWith("Bearer "), "Authorization bearer must be set");

        JwtSigner.Claims claims = new JwtSigner().verify(auth.substring(7),
                new SigningKeyProvider(KEYS).requireKey("svc-kid"));
        assertEquals("svc:order", claims.subject());
        assertEquals("tenant-m2m", claims.tenantId());
        assertEquals(List.of(), claims.permissions(), "service token must be minimal-privilege");
    }

    @Test
    void userAdapterAddsBearerTokenInProduction() throws Exception {
        ServiceTokenIssuer issuer = issuer(60);
        MockClientHttpRequest req = request();
        TenantContext.set("tenant-user-m2m");
        try {
            new com.xsframework.adapter.user.http.TenantHeaderInterceptor(issuer)
                    .intercept(req, new byte[0], NOOP);
        } finally {
            TenantContext.clear();
        }
        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        assertTrue(auth != null && auth.startsWith("Bearer "));
    }

    @Test
    void devHeaderModeHasNoAuthorizationHeader() throws Exception {
        MockClientHttpRequest req = request();
        TenantContext.set("tenant-dev");
        try {
            // No-arg constructor = no supplier = dev header mode.
            new com.xsframework.adapter.audit.http.TenantHeaderInterceptor()
                    .intercept(req, new byte[0], NOOP);
        } finally {
            TenantContext.clear();
        }
        assertEquals("tenant-dev", req.getHeaders().getFirst("X-Tenant-Id"));
        assertNull(req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void noTenantProducesNoServiceToken() throws Exception {
        MockClientHttpRequest req = request();
        new com.xsframework.adapter.audit.http.TenantHeaderInterceptor(issuer(60))
                .intercept(req, new byte[0], NOOP);
        assertNull(req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void issuerReturnsNullWithoutSigningKey() {
        ServiceTokenIssuer noKey = new ServiceTokenIssuer(new JwtSigner(),
                new SigningKeyProvider(""), "svc:order", 60);
        assertNull(noKey.issue("tenant-x"));
    }

    @Test
    void issuerTokenIsShortLivedAndBoundToTenant() {
        ServiceTokenIssuer shortLived = issuer(30);
        String token = shortLived.issue("tenant-ttl");
        JwtSigner.Claims claims = new JwtSigner().verify(token,
                new SigningKeyProvider(KEYS).requireKey("svc-kid"));
        assertEquals("tenant-ttl", claims.tenantId());
        long ttl = claims.expiresAt().getEpochSecond() - java.time.Instant.now().getEpochSecond();
        assertTrue(ttl > 0 && ttl <= 30, "service token TTL must be short, got " + ttl);
    }
}
