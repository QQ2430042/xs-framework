package com.xsframework.api.outbox;

import com.xsframework.common.DomainEvent;

import java.time.Instant;

/**
 * Envelope staged by a business module inside its own local transaction.
 * Carries the tenant explicitly (ADR 0003): no ThreadLocal inheritance is assumed
 * when the relay later picks the row up on another thread.
 */
public record OutboxEvent(
        String eventId,
        String tenantId,
        Instant occurredAt,
        String eventTypeCode,
        String aggregateTypeCode,
        String aggregateId,
        String eventPayloadJson
) implements DomainEvent {
}
