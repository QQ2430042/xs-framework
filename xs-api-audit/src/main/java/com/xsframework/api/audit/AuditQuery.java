package com.xsframework.api.audit;

import java.time.Instant;

/** Query filter for audit events; null fields mean "no constraint". */
public record AuditQuery(
        String tenantId,
        String actionCode,
        Instant from,
        Instant to
) {
    public static AuditQuery all() {
        return new AuditQuery(null, null, null, null);
    }
}
