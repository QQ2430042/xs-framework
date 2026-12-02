package com.xsframework.api.config;

import com.xsframework.common.DomainEvent;

import java.time.Instant;

public record ConfigChangedEvent(
        String eventId,
        String tenantId,
        String configItemId,
        String configKey,
        String changeType,
        Instant occurredAt
) implements DomainEvent {
}
