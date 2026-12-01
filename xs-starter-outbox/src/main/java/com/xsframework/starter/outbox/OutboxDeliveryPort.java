package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxEventView;

/**
 * Sink for a staged event. In the monolith the default is in-process publishing;
 * in a split deployment this is replaced by a broker-backed adapter. ADR 0003.
 */
public interface OutboxDeliveryPort {

    void deliver(OutboxEventView event);
}
