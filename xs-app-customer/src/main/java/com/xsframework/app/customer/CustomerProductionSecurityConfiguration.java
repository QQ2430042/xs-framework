package com.xsframework.app.customer;

import com.xsframework.api.authz.AuthzPort;
import com.xsframework.module.auth.JwtTenantFilter;
import com.xsframework.module.auth.ServiceTokenIssuer;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import com.xsframework.module.authz.interceptor.AuthorizationInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * ADR 0019 FP2 — production security assembly for the standalone customer service.
 *
 * <p>Like the order assembly (ADR 0015), this service owns only the customer tables and must
 * NOT component-scan the whole auth/authz modules: their services and seeder need JPA mappings
 * not registered here. This configuration registers the minimal, DB-free security bean set:
 * {@link JwtSigner} + {@link SigningKeyProvider} for HS256 verification, {@link JwtTenantFilter}
 * to replace header trust, {@link AuthorizationInterceptor} in {@code claims} mode with no
 * local {@link AuthzPort}, and {@link ServiceTokenIssuer} for customer → console calls.</p>
 *
 * <p>Gated on {@code xs.tenant.allow-header=false}; in dev header mode none of these beans
 * exist.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class CustomerProductionSecurityConfiguration {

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

    @Bean
    public ServiceTokenIssuer serviceTokenIssuer(
            JwtSigner jwtSigner,
            SigningKeyProvider signingKeyProvider,
            @Value("${xs.auth.service-subject:svc:customer}") String subject,
            @Value("${xs.auth.service-token-ttl-seconds:60}") long ttlSeconds) {
        return new ServiceTokenIssuer(jwtSigner, signingKeyProvider, subject, ttlSeconds);
    }

    @Bean
    public AuthorizationInterceptor authorizationInterceptor(ObjectProvider<AuthzPort> authzPort) {
        return new AuthorizationInterceptor(authzPort, AuthorizationInterceptor.MODE_CLAIMS);
    }

    @Bean
    public WebMvcConfigurer customerAuthorizationWebConfigurer(
            AuthorizationInterceptor authorizationInterceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(authorizationInterceptor).addPathPatterns("/api/v1/**");
            }
        };
    }
}
