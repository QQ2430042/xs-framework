package com.xsframework.api.audit;

import java.util.List;

public interface AuditPort {
    /** Append one audit event. Idempotent from the caller's perspective; the store always writes a new row. */
    AuditEventView record(RecordAuditCommand command);

    AuditEventView getById(String auditEventId);

    /** Cross-tenant query for the console; each filter is optional. */
    List<AuditEventView> query(AuditQuery query);
}
