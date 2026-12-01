package com.xsframework.adapter.audit.http;

import com.xsframework.api.audit.AuditEventView;
import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.AuditQuery;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.TenantContext;

import java.util.List;

/**
 * Remote implementation of AuditPort. Order (and any other business service) injects
 * AuditPort and never knows whether the sink is local or the console service over HTTP.
 */
public class RemoteAuditPort implements AuditPort {

    private final AuditHttpExchange exchange;

    public RemoteAuditPort(AuditHttpExchange exchange) {
        this.exchange = exchange;
    }

    @Override
    public AuditEventView record(RecordAuditCommand command) {
        String tenantId = command.tenantId() != null && !command.tenantId().isBlank()
                ? command.tenantId()
                : TenantContext.get();
        if (tenantId == null || tenantId.isBlank()) {
            throw new BusinessException(ErrorCode.TENANT_REQUIRED);
        }
        RecordAuditCommand enriched = new RecordAuditCommand(
                tenantId, command.actorId(), command.actorCode(), command.actorType(),
                command.actionCode(), command.targetType(), command.targetId(),
                command.outcomeCode(), command.detailJson(), command.sourceIp());
        return unwrap(exchange.record(enriched));
    }

    @Override
    public AuditEventView getById(String auditEventId) {
        return unwrap(exchange.get(auditEventId));
    }

    @Override
    public List<AuditEventView> query(AuditQuery query) {
        AuditQuery effective = query == null ? AuditQuery.all() : query;
        return unwrap(exchange.query(
                effective.tenantId(),
                effective.actionCode(),
                effective.from() == null ? null : effective.from().toString(),
                effective.to() == null ? null : effective.to().toString()));
    }

    private <T> T unwrap(RemoteResponse<T> response) {
        if (response == null) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Empty response from audit service");
        }
        if (response.isSuccess()) {
            if (response.data() == null) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Audit service returned no data");
            }
            return response.data();
        }
        ErrorCode code = new ErrorCode(response.code(), response.message());
        throw new BusinessException(code, response.message());
    }
}
