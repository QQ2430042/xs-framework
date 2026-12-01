package com.xsframework.adapter.audit.http;

import com.xsframework.api.audit.AuditEventView;
import com.xsframework.api.audit.RecordAuditCommand;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

import java.util.List;

/**
 * Declarative HTTP client for the console service's audit endpoints (ADR 0003).
 * RecordAuditCommand has exactly the same field names as the server-side
 * RecordAuditRequest, so the port command is sent as-is.
 */
@HttpExchange("/api/v1/audit-events")
public interface AuditHttpExchange {

    @PostExchange
    RemoteResponse<AuditEventView> record(@RequestBody RecordAuditCommand command);

    @GetExchange("/{auditEventId}")
    RemoteResponse<AuditEventView> get(@PathVariable String auditEventId);

    @GetExchange
    RemoteResponse<List<AuditEventView>> query(
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String actionCode,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to);
}
