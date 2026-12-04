package com.xsframework.app.product;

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
 * ADR 0020 FP2 — production security assembly for the standalone product service.
 *
 * <p>Like the customer assembly (ADR 0019), this service owns only the product tables and must
 * NOT component-scan the whole auth/authz modules. This configuration registers the minimal,
 * DB-free security bean set: {@link JwtSigner} + {@link SigningKeyProvider} for HS256 verification,
 * {@link JwtTenantFilter} to replace header trust, {@link AuthorizationInterceptor} in {@code claims}
 * mode with no local {@link AuthzPort}, and {@link ServiceTokenIssuer} for product → console calls.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class ProductProductionSecurityConfiguration {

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
            @Value("${xs.auth.service-subject:svc:product}") String subject,
            @Value("${xs.auth.service-token-ttl-seconds:60}") long ttlSeconds) {
        return new ServiceTokenIssuer(jwtSigner, signingKeyProvider, subject, ttlSeconds);
    }

    @Bean
    public AuthorizationInterceptor authorizationInterceptor(ObjectProvider<AuthzPort> authzPort) {
        return new AuthorizationInterceptor(authzPort, AuthorizationInterceptor.MODE_CLAIMS);
    }

    @Bean
    public WebMvcConfigurer productAuthorizationWebConfigurer(
            AuthorizationInterceptor authorizationInterceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(authorizationInterceptor).addPathPatterns("/api/v1/**");
            }
        };
    }
}
