package com.xsframework.api.audit;

/** Command to append one audit event. All fields are explicit; the recorder does not guess. */
public record RecordAuditCommand(
        String tenantId,
        String actorId,
        String actorCode,
        String actorType,
        String actionCode,
        String targetType,
        String targetId,
        String outcomeCode,
        String detailJson,
        String sourceIp
) {
}
