package com.xsframework.starter.outbox;

import com.xsframework.api.outbox.OutboxEventView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default sink: in-process publishing. ADR 0003 keeps in-process event delivery in the
 * monolith; a split deployment replaces this bean with a broker-backed adapter without
 * touching any business module.
 */
public class InProcessOutboxDelivery implements OutboxDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(InProcessOutboxDelivery.class);

    @Override
    public void deliver(OutboxEventView event) {
        log.info("Outbox event delivered in-process: typeCode={} aggregateTypeCode={} aggregateId={} tenantId={}",
                event.eventTypeCode(), event.aggregateTypeCode(), event.aggregateId(), event.tenantId());
    }
}
