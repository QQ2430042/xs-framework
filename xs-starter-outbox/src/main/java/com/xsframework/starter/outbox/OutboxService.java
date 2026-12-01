package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxDispatchResult;
import com.xsframework.api.outbox.OutboxEvent;
import com.xsframework.api.outbox.OutboxEventView;
import com.xsframework.api.outbox.OutboxPort;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;

import java.util.List;

/**
 * Facade over the JDBC store and the relay. {@link #append} intentionally carries no
 * {@code @Transactional} of its own: it uses the same DataSource as the business module,
 * so it joins the caller's transaction via {@code DataSourceUtils}. A business rollback
 * therefore also removes the staged event — the whole point of a transactional outbox.
 */
public class OutboxService implements OutboxPort {

    private static final String OUTBOX_CODE_PREFIX = "OE";

    private final OutboxJdbcRepository repository;
    private final OutboxRelay relay;

    public OutboxService(OutboxJdbcRepository repository, OutboxRelay relay) {
        this.repository = repository;
        this.relay = relay;
    }

    @Override
    public OutboxEventView append(OutboxEvent event) {
        String tenantId = TenantContext.require();
        if (event == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "outbox event is required");
        }
        if (event.tenantId() == null || !tenantId.equals(event.tenantId())) {
            throw new BusinessException(ErrorCode.TENANT_REQUIRED, "event tenant does not match context");
        }
        return repository.append(Ids.uuid(), Ids.businessCode(OUTBOX_CODE_PREFIX), event);
    }

    @Override
    public List<OutboxEventView> findByTenant(String deliveryStatusCode) {
        return repository.findByTenant(TenantContext.require(), deliveryStatusCode);
    }

    @Override
    public OutboxEventView getById(String outboxEventId) {
        return repository.findById(TenantContext.require(), outboxEventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Outbox event not found"));
    }

    @Override
    public OutboxDispatchResult dispatchPending(int batchSize) {
        return relay.dispatch(batchSize);
    }

    @Override
    public OutboxEventView retry(String outboxEventId) {
        String tenantId = TenantContext.require();
        if (!repository.resetForRetry(tenantId, outboxEventId, java.time.Instant.now())) {
            throw new BusinessException(ErrorCode.OUTBOX_RETRY_NOT_ALLOWED);
        }
        return getById(outboxEventId);
    }
}
