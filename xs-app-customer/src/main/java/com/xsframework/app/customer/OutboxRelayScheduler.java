package com.xsframework.app.customer;

import com.xsframework.starter.outbox.OutboxRelay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Drives the outbox relay without a manual HTTP trigger (ADR 0012 batch-job path). Each run
 * opens tenant contexts explicitly inside OutboxRelay, so the scheduler thread does not need
 * to inherit any ThreadLocal.
 */
@Component
@ConditionalOnProperty(prefix = "xs.outbox", name = "relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxRelay relay;

    public OutboxRelayScheduler(OutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(
            fixedDelayString = "${xs.outbox.relay-interval-ms:5000}",
            initialDelayString = "${xs.outbox.relay-initial-delay-ms:5000}")
    public void dispatchPending() {
        try {
            relay.dispatch(0);
        } catch (RuntimeException ex) {
            log.warn("Outbox relay batch failed: {}", ex.getMessage());
        }
    }
}
