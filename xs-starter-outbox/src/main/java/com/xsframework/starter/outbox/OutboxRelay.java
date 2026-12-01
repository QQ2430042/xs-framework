package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxDispatchResult;
import com.xsframework.api.outbox.OutboxEventView;
import com.xsframework.common.TenantContext;
import com.xsframework.common.TraceContext;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.List;

/**
 * Drives the delivery state machine. ADR 0003 requires async consumers to open their
 * tenant context explicitly, so the relay iterates the distinct tenants that have due
 * events and processes each one inside {@link TenantContext#call}.
 *
 * <pre>
 * PENDING --(deliver ok)------------------&gt; PUBLISHED
 * PENDING --(fail, attempts &lt; max)--------&gt; PENDING (attempts+1, nextRetryAt = now + backoff)
 * PENDING --(fail, attempts &gt;= max)-------&gt; FAILED
 * FAILED  --(manual retry)----------------&gt; PENDING (attempts reset to 0)
 * </pre>
 */
public class OutboxRelay {

    /**
     * Must equal {@code TenantIdResolver.SENTINEL}: on PostgreSQL the relay discovery
     * query needs a connection without a request tenant, and V16 grants that exact
     * state a read-only policy that can enumerate due tenant ids. Kept as a local
     * constant so xs-starter-outbox does not depend on xs-starter-data.
     */
    private static final String RELAY_DISCOVERY_TENANT = "__none__";

    private final OutboxJdbcRepository repository;
    private final OutboxDeliveryPort deliveryPort;
    private final OutboxProperties properties;

    public OutboxRelay(OutboxJdbcRepository repository,
                       OutboxDeliveryPort deliveryPort,
                       OutboxProperties properties) {
        this.repository = repository;
        this.deliveryPort = deliveryPort;
        this.properties = properties;
    }

    /**
     * Entry point. An HTTP-triggered dispatch already inherits the request's trace
     * context (TraceIdFilter); a scheduled batch run has none, so it opens an
     * explicit one and bridges it into MDC (ADR 0013 / ADR 0012 batch-job path).
     */
    public OutboxDispatchResult dispatch(int batchSize) {
        if (TraceContext.current() != null) {
            return dispatchInternal(batchSize);
        }
        return TraceContext.call(TraceContext.generate(), () -> {
            MDC.put(TraceContext.MDC_KEY, TraceContext.current());
            try {
                return dispatchInternal(batchSize);
            } finally {
                MDC.remove(TraceContext.MDC_KEY);
            }
        });
    }

    private OutboxDispatchResult dispatchInternal(int batchSize) {
        int effectiveBatch = batchSize <= 0
                ? properties.getDispatchBatchSize()
                : Math.min(batchSize, properties.getDispatchBatchSize());
        Instant now = Instant.now();

        int claimed = 0;
        int published = 0;
        int retried = 0;
        int failed = 0;

        // Batch-job path: no ThreadLocal inheritance. Discovery runs in the sentinel
        // context (V16 relay policy), then each tenant is opened explicitly.
        List<String> tenantIds = TenantContext.call(RELAY_DISCOVERY_TENANT,
                () -> repository.findTenantsWithDueEvents(now));
        for (String tenantId : tenantIds) {
            List<OutboxEventView> due = TenantContext.call(tenantId,
                    () -> repository.findDueForTenant(tenantId, effectiveBatch, now));
            for (OutboxEventView event : due) {
                claimed++;
                // Optimistic claim keeps concurrent relay instances from double-delivering.
                if (!TenantContext.call(tenantId,
                        () -> repository.claim(tenantId, event.outboxEventId(), event.deliveryAttemptCount()))) {
                    continue;
                }
                try {
                    TenantContext.call(tenantId, () -> {
                        deliveryPort.deliver(event);
                        return null;
                    });
                    TenantContext.call(tenantId, () -> {
                        repository.markPublished(tenantId, event.outboxEventId(), Instant.now());
                        return null;
                    });
                    published++;
                } catch (RuntimeException ex) {
                    int attemptsAfter = event.deliveryAttemptCount() + 1;
                    String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    if (attemptsAfter >= properties.getMaxDeliveryAttempts()) {
                        TenantContext.call(tenantId, () -> {
                            repository.markFailed(tenantId, event.outboxEventId(), message, Instant.now());
                            return null;
                        });
                        failed++;
                    } else {
                        Instant nextRetryAt = Instant.now().plusSeconds(properties.getRetryBackoffSeconds());
                        TenantContext.call(tenantId, () -> {
                            repository.markRetry(tenantId, event.outboxEventId(), nextRetryAt, message, Instant.now());
                            return null;
                        });
                        retried++;
                    }
                }
            }
        }
        return new OutboxDispatchResult(claimed, published, retried, failed);
    }
}
