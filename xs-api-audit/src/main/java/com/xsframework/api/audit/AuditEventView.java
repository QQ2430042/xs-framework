package com.xsframework.api.audit;

import java.time.Instant;

public record AuditEventView(
        String auditEventId,
        String auditEventCode,
        String tenantId,
        String actorId,
        String actorCode,
        String actorType,
        String actionCode,
        String targetType,
        String targetId,
        String outcomeCode,
        String detailJson,
        String sourceIp,
        Instant occurredAt
) {
}
