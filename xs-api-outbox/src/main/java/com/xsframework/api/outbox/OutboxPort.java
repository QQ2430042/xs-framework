package com.xsframework.api.outbox;

import java.util.List;

/**
 * Port used by business modules to stage events and by the console to inspect/replay them.
 * Implementations must join the caller's transaction when {@link #append} is called,
 * so a business rollback also removes the staged event.
 */
public interface OutboxPort {

    OutboxEventView append(OutboxEvent event);

    List<OutboxEventView> findByTenant(String deliveryStatusCode);

    OutboxEventView getById(String outboxEventId);

    OutboxDispatchResult dispatchPending(int batchSize);

    OutboxEventView retry(String outboxEventId);
}
