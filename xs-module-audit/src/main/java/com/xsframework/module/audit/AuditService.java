package com.xsframework.module.audit;

import com.xsframework.api.audit.AuditEventView;
import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.AuditQuery;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class AuditService implements AuditPort {

    private static final String EVENT_CODE_PREFIX = "AE";
    private static final String DEFAULT_ACTOR_TYPE = "SYSTEM";
    private static final String OUTCOME_SUCCESS = "SUCCESS";
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW,
            rollbackFor = Exception.class)
    public AuditEventView record(RecordAuditCommand command) {
        String tenantId = command.tenantId() != null && !command.tenantId().isBlank()
                ? command.tenantId()
                : TenantContext.get();
        if (tenantId == null || tenantId.isBlank()) {
            throw new BusinessException(ErrorCode.TENANT_REQUIRED);
        }
        String actorType = command.actorType() != null && !command.actorType().isBlank()
                ? command.actorType() : DEFAULT_ACTOR_TYPE;
        String outcomeCode = command.outcomeCode() != null && !command.outcomeCode().isBlank()
                ? command.outcomeCode() : OUTCOME_SUCCESS;

        AuditEventEntity entity = AuditEventEntity.create(
                Ids.businessCode(EVENT_CODE_PREFIX),
                tenantId,
                command.actorId(),
                command.actorCode(),
                actorType,
                command.actionCode(),
                command.targetType(),
                command.targetId(),
                outcomeCode,
                command.detailJson(),
                command.sourceIp(),
                Instant.now());
        AuditEventEntity saved = repository.saveAndFlush(entity);
        // ADR 0013: the MDC pattern puts the propagated trace id on this line, so a
        // cross-service audit write can be grepped end to end in a split deployment.
        log.info("Audit event recorded: actionCode={} tenantId={} auditEventId={}",
                command.actionCode(), tenantId, saved.getId());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public AuditEventView getById(String auditEventId) {
        return repository.findById(auditEventId).map(this::toView)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEventView> query(AuditQuery query) {
        AuditQuery effective = query == null ? AuditQuery.all() : query;
        return repository.query(effective.tenantId(), effective.actionCode(), effective.from(), effective.to())
                .stream().map(this::toView).toList();
    }

    private AuditEventView toView(AuditEventEntity e) {
        return new AuditEventView(
                e.getId(),
                e.getAuditEventCode(),
                e.getTenantId(),
                e.getActorId(),
                e.getActorCode(),
                e.getActorType(),
                e.getActionCode(),
                e.getTargetType(),
                e.getTargetId(),
                e.getOutcomeCode(),
                e.getDetailJson(),
                e.getSourceIp(),
                e.getOccurredAt());
    }
}
