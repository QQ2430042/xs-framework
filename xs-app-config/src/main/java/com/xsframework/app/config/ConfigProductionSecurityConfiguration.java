package com.xsframework.app.config;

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
 * ADR 0016 FP4 — JWT verification for the standalone config service.
 *
 * <p>The config service has no {@code @RequirePermission} endpoints, so the only
 * production requirement is tenant identity from a verified JWT (not a client header).
 * The three DB-free beans below replace header trust. The assembly deliberately does
 * NOT component-scan {@code module.auth}; those beans are registered explicitly.</p>
 *
 * <p>Gated on {@code xs.tenant.allow-header=false}: in dev the starter-web header filter
 * supplies the tenant and none of these beans exist.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class ConfigProductionSecurityConfiguration {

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
