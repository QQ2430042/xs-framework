package com.xsframework.adapter.audit.http;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.common.ServiceTokenSupplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * Registers the HTTP-backed AuditPort only when explicitly switched to remote mode.
 * In local mode (or when xs-module-audit is assembled) the local AuditService owns the port.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "xs.adapters.audit", name = "mode", havingValue = "remote")
public class AuditHttpAdapterAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RestClient auditRestClient(
            @Value("${xs.adapters.audit.base-url:http://127.0.0.1:18088}") String baseUrl,
            ObjectProvider<ServiceTokenSupplier> serviceTokenSupplier) {
        // ADR 0015: in production the issuer adds a signed M2M Authorization header; in dev
        // header mode there is no ServiceTokenSupplier bean, so getIfAvailable() is null.
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(new TenantHeaderInterceptor(serviceTokenSupplier.getIfAvailable()))
                .build();
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditHttpExchange auditHttpExchange(RestClient auditRestClient) {
        HttpServiceProxyFactory factory = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(auditRestClient))
                .build();
        return factory.createClient(AuditHttpExchange.class);
    }

    @Bean
    @ConditionalOnMissingBean(AuditPort.class)
    public AuditPort remoteAuditPort(AuditHttpExchange exchange) {
        return new RemoteAuditPort(exchange);
    }
}
