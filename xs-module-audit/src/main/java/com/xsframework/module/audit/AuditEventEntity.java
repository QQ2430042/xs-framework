package com.xsframework.module.audit;

import com.xsframework.starter.data.GlobalEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

/**
 * Append-only audit event on the control plane. Uses GlobalEntity because the console queries
 * across tenants; tenant_id is a plain column, not an @TenantId discriminator.
 */
@Entity
@Table(name = "st_audit_event")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "audit_event_id", length = 36, nullable = false))
public class AuditEventEntity extends GlobalEntity {

    @Column(name = "audit_event_code", length = 16, nullable = false)
    private String auditEventCode;

    @Column(name = "tenant_id", length = 36, nullable = false)
    private String tenantId;

    @Column(name = "actor_id", length = 36)
    private String actorId;

    @Column(name = "actor_code", length = 16)
    private String actorCode;

    @Column(name = "actor_type", length = 16, nullable = false)
    private String actorType;

    @Column(name = "action_code", length = 64, nullable = false)
    private String actionCode;

    @Column(name = "target_type", length = 64)
    private String targetType;

    @Column(name = "target_id", length = 36)
    private String targetId;

    @Column(name = "outcome_code", length = 16, nullable = false)
    private String outcomeCode;

    @Lob
    @Column(name = "detail_json")
    private String detailJson;

    @Column(name = "source_ip", length = 64)
    private String sourceIp;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected AuditEventEntity() {
    }

    private AuditEventEntity(String auditEventCode, String tenantId, String actorId, String actorCode,
                             String actorType, String actionCode, String targetType, String targetId,
                             String outcomeCode, String detailJson, String sourceIp, Instant occurredAt) {
        this.auditEventCode = auditEventCode;
        this.tenantId = tenantId;
        this.actorId = actorId;
        this.actorCode = actorCode;
        this.actorType = actorType;
        this.actionCode = actionCode;
        this.targetType = targetType;
        this.targetId = targetId;
        this.outcomeCode = outcomeCode;
        this.detailJson = detailJson;
        this.sourceIp = sourceIp;
        this.occurredAt = occurredAt;
    }

    public static AuditEventEntity create(String auditEventCode, String tenantId, String actorId, String actorCode,
                                          String actorType, String actionCode, String targetType, String targetId,
                                          String outcomeCode, String detailJson, String sourceIp, Instant occurredAt) {
        return new AuditEventEntity(auditEventCode, tenantId, actorId, actorCode, actorType, actionCode,
                targetType, targetId, outcomeCode, detailJson, sourceIp, occurredAt);
    }

    public String getAuditEventCode() { return auditEventCode; }
    public String getTenantId() { return tenantId; }
    public String getActorId() { return actorId; }
    public String getActorCode() { return actorCode; }
    public String getActorType() { return actorType; }
    public String getActionCode() { return actionCode; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public String getOutcomeCode() { return outcomeCode; }
    public String getDetailJson() { return detailJson; }
    public String getSourceIp() { return sourceIp; }
    public Instant getOccurredAt() { return occurredAt; }
}
