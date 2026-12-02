package com.xsframework.api.audit;

import com.xsframework.common.DomainEvent;

import java.time.Instant;

public record AuditEventRecordedEvent(
        String eventId,
        String tenantId,
        String auditEventId,
        String actionCode,
        Instant occurredAt
) implements DomainEvent {
}
