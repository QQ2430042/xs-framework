package com.xsframework.app.authz;

import com.xsframework.module.auth.JwtTenantFilter;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * ADR 0016 FP2 — JWT verification for the standalone authorization service.
 *
 * <p>The authz service owns the RBAC tables, so {@code AuthorizationInterceptor} and
 * {@code AuthzWebConfiguration} are already component-scanned from {@code module.authz}
 * and enforce permissions in {@code local} mode against the local {@code AuthzPort}.
 * The only missing piece in production is tenant identity from a verified JWT: the three
 * DB-free auth beans below replace header trust. The assembly deliberately does NOT
 * component-scan {@code module.auth} (whose {@code AuthKeyBootstrap}/{@code AuthService}
 * need auth tables that are not mapped here), so those beans are registered explicitly.</p>
 *
 * <p>Gated on {@code xs.tenant.allow-header=false}: in dev the starter-web header filter
 * supplies the tenant and none of these beans exist.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class AuthzProductionSecurityConfiguration {

    @Bean
    public JwtSigner jwtSigner() {
        return new JwtSigner();
    }

    @Bean
    public SigningKeyProvider signingKeyProvider(
            @Value("${xs.auth.signing-keys:}") String signingKeys) {
        return new SigningKeyProvider(signingKeys);
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    public JwtTenantFilter jwtTenantFilter(JwtSigner jwtSigner,
                                           SigningKeyProvider signingKeyProvider) {
        return new JwtTenantFilter(jwtSigner, signingKeyProvider);
    }
}
