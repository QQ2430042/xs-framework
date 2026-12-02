package com.xsframework.module.auth;

import com.xsframework.common.Ids;
import com.xsframework.common.ServiceTokenSupplier;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * ADR 0015 — issues short-lived machine-to-machine service tokens for split deployments.
 *
 * <p>Registered only in production mode ({@code xs.tenant.allow-header=false}). In dev
 * header mode no {@link ServiceTokenSupplier} bean exists, so remote adapters do not add an
 * {@code Authorization} header and every pre-ADR-0015 test keeps its original behavior.</p>
 *
 * <p>The token is deliberately minimal-privilege: a distinct service subject, the active
 * tenant, an empty permission snapshot and a very short TTL. It exists only to pass the
 * control plane's {@link JwtTenantFilter} signature check on internal endpoints (audit
 * writes have no {@code @RequirePermission}); it never carries a user's authority.</p>
 */
@Component
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class ServiceTokenIssuer implements ServiceTokenSupplier {

    private final JwtSigner jwtSigner;
    private final SigningKeyProvider signingKeyProvider;
    private final String subject;
    private final long ttlSeconds;

    public ServiceTokenIssuer(JwtSigner jwtSigner,
                              SigningKeyProvider signingKeyProvider,
                              @Value("${xs.auth.service-subject:svc:framework}") String subject,
                              @Value("${xs.auth.service-token-ttl-seconds:60}") long ttlSeconds) {
        this.jwtSigner = jwtSigner;
        this.signingKeyProvider = signingKeyProvider;
        this.subject = subject;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public String issue(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return null;
        }
        String kid = signingKeyProvider.firstKid();
        if (kid == null) {
            // No signing key configured: degrade to header-only (no Authorization header).
            return null;
        }
        Instant now = Instant.now();
        return jwtSigner.sign(subject, tenantId, Ids.uuid(), kid,
                signingKeyProvider.requireKey(kid), now,
                now.plusSeconds(ttlSeconds), List.of());
    }
}
