package com.xsframework.app.customer;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.starter.outbox.OutboxDeliveryPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Assembly-level decision (ADR 0003 / ADR 0012 / ADR 0019): in a split deployment the local
 * outbox relay publishes staged customer events to the console service over HTTP instead of
 * an in-process sink. Business code is untouched — only the OutboxDeliveryPort bean changes.
 */
@Configuration
@ConditionalOnProperty(prefix = "xs.outbox", name = "delivery-mode", havingValue = "remote-audit")
public class AuditOutboxDeliveryConfiguration {

    @Bean
    @Primary
    public OutboxDeliveryPort auditOutboxDelivery(AuditPort auditPort) {
        return event -> auditPort.record(new RecordAuditCommand(
                event.tenantId(),
                null,
                "OUTBOX_RELAY",
                "SYSTEM",
                event.eventTypeCode(),
                event.aggregateTypeCode(),
                event.aggregateId(),
                "SUCCESS",
                event.eventPayloadJson(),
                null));
    }
}
