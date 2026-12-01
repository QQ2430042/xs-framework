package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxDeliveryStatus;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxEventView;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Pure JDBC store for the shared outbox table. Every statement carries {@code tenant_id}
 * explicitly: native SQL is never covered by Hibernate {@code @TenantId} (ADR 0003), and on
 * PostgreSQL the RLS policy is only a second line of defence. The relay claims rows with a
 * conditional update (optimistic concurrency) so H2 and PG behave identically.
 */
public class OutboxJdbcRepository {

    private static final String COLUMNS = """
            outbox_event_id, outbox_event_code, tenant_id, event_id,
            event_type_code, aggregate_type_code, aggregate_id, event_payload_json,
            occurred_at, delivery_status_code, delivery_attempt_count, next_retry_at,
            published_at, last_error_message
            """;

    private final JdbcClient jdbcClient;

    public OutboxJdbcRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public OutboxEventView append(String outboxEventId, String outboxEventCode, OutboxEvent event) {
        Instant now = Instant.now();
        jdbcClient.sql("""
                        INSERT INTO st_outbox_event (
                            outbox_event_id, outbox_event_code, tenant_id, event_id,
                            event_type_code, aggregate_type_code, aggregate_id, event_payload_json,
                            occurred_at, delivery_status_code, delivery_attempt_count, next_retry_at,
                            version, created_by, created_at, deleted_flag
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, ?, ?, FALSE)
                        """)
                .param(outboxEventId)
                .param(outboxEventCode)
                .param(event.tenantId())
                .param(event.eventId())
                .param(event.eventTypeCode())
                .param(event.aggregateTypeCode())
                .param(event.aggregateId())
                .param(event.eventPayloadJson() == null ? "{}" : event.eventPayloadJson())
                .param(toTimestamp(event.occurredAt()))
                .param(OutboxDeliveryStatus.PENDING)
                .param(toTimestamp(now))
                .param(event.tenantId())
                .param(toTimestamp(now))
                .update();
        return findById(event.tenantId(), outboxEventId).orElseThrow();
    }

    public List<OutboxEventView> findByTenant(String tenantId, String deliveryStatusCode) {
        boolean filtered = deliveryStatusCode != null && !deliveryStatusCode.isBlank();
        String sql = "SELECT " + COLUMNS
                + " FROM st_outbox_event WHERE tenant_id = ? AND deleted_flag = FALSE"
                + (filtered ? " AND delivery_status_code = ?" : "")
                + " ORDER BY occurred_at DESC";
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql).param(tenantId);
        if (filtered) {
            spec = spec.param(deliveryStatusCode);
        }
        return spec.query(this::mapRow).list();
    }

    public Optional<OutboxEventView> findById(String tenantId, String outboxEventId) {
        return jdbcClient.sql("SELECT " + COLUMNS
                        + " FROM st_outbox_event WHERE tenant_id = ? AND outbox_event_id = ? AND deleted_flag = FALSE")
                .param(tenantId).param(outboxEventId).query(this::mapRow).optional();
    }

    /** Rows a relay may attempt right now, scoped to one tenant. */
    public List<OutboxEventView> findDueForTenant(String tenantId, int limit, Instant now) {
        return jdbcClient.sql("SELECT " + COLUMNS
                        + " FROM st_outbox_event WHERE tenant_id = ? AND deleted_flag = FALSE"
                        + " AND delivery_status_code = ? AND next_retry_at <= ?"
                        + " ORDER BY occurred_at ASC LIMIT ?")
                .param(tenantId)
                .param(OutboxDeliveryStatus.PENDING)
                .param(toTimestamp(now))
                .param(limit)
                .query(this::mapRow).list();
    }

    /** Optimistic claim: only the caller that still sees the old attempt count wins. */
    public boolean claim(String tenantId, String outboxEventId, int expectedAttemptCount) {
        return jdbcClient.sql("""
                        UPDATE st_outbox_event SET delivery_status_code = ?, version = version + 1,
                            updated_at = ?, updated_by = ?
                        WHERE tenant_id = ? AND outbox_event_id = ?
                          AND delivery_status_code = ? AND delivery_attempt_count = ?
                          AND deleted_flag = FALSE
                        """)
                .param(OutboxDeliveryStatus.PENDING)
                .param(toTimestamp(Instant.now())).param(tenantId)
                .param(tenantId).param(outboxEventId)
                .param(OutboxDeliveryStatus.PENDING).param(expectedAttemptCount)
                .update() == 1;
    }

    public void markPublished(String tenantId, String outboxEventId, Instant now) {
        jdbcClient.sql("""
                        UPDATE st_outbox_event SET delivery_status_code = ?, published_at = ?,
                            last_error_message = NULL, delivery_attempt_count = delivery_attempt_count + 1,
                            version = version + 1, updated_at = ?, updated_by = ?
                        WHERE tenant_id = ? AND outbox_event_id = ? AND deleted_flag = FALSE
                        """)
                .param(OutboxDeliveryStatus.PUBLISHED).param(toTimestamp(now))
                .param(toTimestamp(now)).param(tenantId)
                .param(tenantId).param(outboxEventId)
                .update();
    }

    public void markRetry(String tenantId, String outboxEventId, Instant nextRetryAt, String errorMessage, Instant now) {
        jdbcClient.sql("""
                        UPDATE st_outbox_event SET delivery_status_code = ?, next_retry_at = ?,
                            last_error_message = ?, delivery_attempt_count = delivery_attempt_count + 1,
                            version = version + 1, updated_at = ?, updated_by = ?
                        WHERE tenant_id = ? AND outbox_event_id = ? AND deleted_flag = FALSE
                        """)
                .param(OutboxDeliveryStatus.PENDING).param(toTimestamp(nextRetryAt))
                .param(truncate(errorMessage)).param(toTimestamp(now)).param(tenantId)
                .param(tenantId).param(outboxEventId)
                .update();
    }

    public void markFailed(String tenantId, String outboxEventId, String errorMessage, Instant now) {
        jdbcClient.sql("""
                        UPDATE st_outbox_event SET delivery_status_code = ?, published_at = NULL,
                            last_error_message = ?, delivery_attempt_count = delivery_attempt_count + 1,
                            version = version + 1, updated_at = ?, updated_by = ?
                        WHERE tenant_id = ? AND outbox_event_id = ? AND deleted_flag = FALSE
                        """)
                .param(OutboxDeliveryStatus.FAILED).param(truncate(errorMessage))
                .param(toTimestamp(now)).param(tenantId)
                .param(tenantId).param(outboxEventId)
                .update();
    }

    /** Manual requeue of a FAILED row: attempts are reset so the state machine starts fresh. */
    public boolean resetForRetry(String tenantId, String outboxEventId, Instant now) {
        return jdbcClient.sql("""
                        UPDATE st_outbox_event SET delivery_status_code = ?, delivery_attempt_count = 0,
                            next_retry_at = ?, published_at = NULL, last_error_message = NULL,
                            version = version + 1, updated_at = ?, updated_by = ?
                        WHERE tenant_id = ? AND outbox_event_id = ?
                          AND delivery_status_code = ? AND deleted_flag = FALSE
                        """)
                .param(OutboxDeliveryStatus.PENDING).param(toTimestamp(now))
                .param(toTimestamp(now)).param(tenantId)
                .param(tenantId).param(outboxEventId)
                .param(OutboxDeliveryStatus.FAILED)
                .update() == 1;
    }

    /** Batch-job path: the distinct tenants that currently have due events. */
    public List<String> findTenantsWithDueEvents(Instant now) {
        return jdbcClient.sql("""
                        SELECT DISTINCT tenant_id FROM st_outbox_event
                        WHERE deleted_flag = FALSE AND delivery_status_code = ? AND next_retry_at <= ?
                        """)
                .param(OutboxDeliveryStatus.PENDING).param(toTimestamp(now))
                .query((rs, rowNum) -> rs.getString("tenant_id")).list();
    }

    private OutboxEventView mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new OutboxEventView(
                rs.getString("outbox_event_id"),
                rs.getString("outbox_event_code"),
                rs.getString("tenant_id"),
                rs.getString("event_id"),
                rs.getString("event_type_code"),
                rs.getString("aggregate_type_code"),
                rs.getString("aggregate_id"),
                rs.getString("event_payload_json"),
                toInstant(rs.getTimestamp("occurred_at")),
                rs.getString("delivery_status_code"),
                rs.getInt("delivery_attempt_count"),
                toInstant(rs.getTimestamp("next_retry_at")),
                toInstant(rs.getTimestamp("published_at")),
                rs.getString("last_error_message"));
    }

    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.valueOf(LocalDateTime.ofInstant(instant, ZoneOffset.UTC));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC);
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 512 ? message : message.substring(0, 512);
    }
}
