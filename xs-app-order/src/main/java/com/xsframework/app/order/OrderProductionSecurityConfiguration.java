package com.xsframework.app.order;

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
 * ADR 0015 FP3 — production security assembly for the standalone order service.
 *
 * <p>The order service owns only the order tables. It must NOT component-scan the whole
 * auth/authz modules: {@code AuthKeyBootstrap}, {@code AuthService}, {@code AuthzService}
 * and {@code PermissionPointSeeder} all need repositories and entities whose JPA mappings
 * are not registered in this assembly ({@code @EntityScan} / {@code @EnableJpaRepositories}
 * stay pointed at {@code com.xsframework.module.order}). Instead this configuration
 * registers the minimal, DB-free security bean set explicitly:</p>
 * <ul>
 *   <li>{@link JwtSigner} + {@link SigningKeyProvider} — HS256 verification of user tokens</li>
 *   <li>{@link JwtTenantFilter} — replaces header trust with a verified JWT</li>
 *   <li>{@link AuthorizationInterceptor} in {@code claims} mode — decides from the signed
 *       permission snapshot, with no local {@link AuthzPort} bean at all</li>
 *   <li>{@link ServiceTokenIssuer} — signs short-lived M2M tokens for order → console calls</li>
 * </ul>
 *
 * <p>Claims enforcement is pinned here rather than read from
 * {@code xs.authz.enforcement}: this assembly has no authorization store, so {@code local}
 * mode could never be valid. Keeping it out of {@code application-prod.yml} also avoids
 * clashing with the control plane's own profile files on a shared test classpath.</p>
 *
 * <p>The whole configuration is gated on {@code xs.tenant.allow-header=false}. In dev header
 * mode none of these beans exist, so remote adapters find no {@code ServiceTokenSupplier}
 * and keep their pre-ADR-0015 behavior.</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.tenant", name = "allow-header", havingValue = "false")
public class OrderProductionSecurityConfiguration {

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
            @Value("${xs.auth.service-subject:svc:order}") String subject,
            @Value("${xs.auth.service-token-ttl-seconds:60}") long ttlSeconds) {
        return new ServiceTokenIssuer(jwtSigner, signingKeyProvider, subject, ttlSeconds);
    }

    @Bean
    public AuthorizationInterceptor authorizationInterceptor(ObjectProvider<AuthzPort> authzPort) {
        return new AuthorizationInterceptor(authzPort, AuthorizationInterceptor.MODE_CLAIMS);
    }

    @Bean
    public WebMvcConfigurer orderAuthorizationWebConfigurer(
            AuthorizationInterceptor authorizationInterceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(authorizationInterceptor).addPathPatterns("/api/v1/**");
            }
        };
    }
}
