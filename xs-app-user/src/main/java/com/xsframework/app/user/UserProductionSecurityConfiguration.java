package com.xsframework.app.user;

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
 * ADR 0016 FP3 — production security assembly for the standalone user service.
 *
 * <p>The user service owns only the user tables, so it has no local authorization
 * store. Permission decisions for {@code user:create} are made from the JWT's signed
 * permission snapshot in {@code claims} mode — the same DB-free pattern as the order
 * service (ADR 0015). {@code AuthzPort} is intentionally absent, so no cross-DB RBAC
 * lookup happens. Claims mode is pinned here, not in application-prod.yml, to avoid
 * clashing with the control plane's local enforcement on a shared test classpath.</p>
 *
 * <p>Gated on {@code xs.tenant.allow-header=false}: in dev header mode none of these
 * beans exist and the service keeps its pre-ADR-0016 behavior.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class UserProductionSecurityConfiguration {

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
            @Value("${xs.auth.service-subject:svc:user}") String subject,
            @Value("${xs.auth.service-token-ttl-seconds:60}") long ttlSeconds) {
        return new ServiceTokenIssuer(jwtSigner, signingKeyProvider, subject, ttlSeconds);
    }

    @Bean
    public AuthorizationInterceptor authorizationInterceptor(ObjectProvider<AuthzPort> authzPort) {
        return new AuthorizationInterceptor(authzPort, AuthorizationInterceptor.MODE_CLAIMS);
    }

    @Bean
    public WebMvcConfigurer userAuthorizationWebConfigurer(
            AuthorizationInterceptor authorizationInterceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(authorizationInterceptor).addPathPatterns("/api/v1/**");
            }
        };
    }
}
