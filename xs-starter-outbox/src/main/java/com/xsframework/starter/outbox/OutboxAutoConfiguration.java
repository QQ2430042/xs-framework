package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxPort;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Wires the transactional outbox. Business modules only depend on {@code xs-api-outbox};
 * this starter is an assembly-level concern. The {@link OutboxController} is picked up by
 * the application's component scan over {@code com.xsframework.starter}.
 */
@AutoConfiguration
@EnableConfigurationProperties(OutboxProperties.class)
public class OutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboxJdbcRepository outboxJdbcRepository(JdbcClient jdbcClient) {
        return new OutboxJdbcRepository(jdbcClient);
    }

    @Bean
    @ConditionalOnMissingBean(OutboxDeliveryPort.class)
    public OutboxDeliveryPort outboxDeliveryPort() {
        return new InProcessOutboxDelivery();
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxRelay outboxRelay(OutboxJdbcRepository repository,
                                   OutboxDeliveryPort deliveryPort,
                                   OutboxProperties properties) {
        return new OutboxRelay(repository, deliveryPort, properties);
    }

    @Bean
    @ConditionalOnMissingBean(OutboxPort.class)
    public OutboxPort outboxPort(OutboxJdbcRepository repository, OutboxRelay relay) {
        return new OutboxService(repository, relay);
    }
}
