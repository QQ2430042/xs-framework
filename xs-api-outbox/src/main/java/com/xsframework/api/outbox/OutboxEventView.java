package com.xsframework.api.outbox;

import java.time.Instant;

/** Read model of one staged outbox row. */
public record OutboxEventView(
        String outboxEventId,
        String outboxEventCode,
        String tenantId,
        String eventId,
        String eventTypeCode,
        String aggregateTypeCode,
        String aggregateId,
        String eventPayloadJson,
        Instant occurredAt,
        String deliveryStatusCode,
        int deliveryAttemptCount,
        Instant nextRetryAt,
        Instant publishedAt,
        String lastErrorMessage
) {
}
