package com.xsframework.api.outbox;

/** Delivery state machine states. */
public final class OutboxDeliveryStatus {

    public static final String PENDING = "PENDING";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String FAILED = "FAILED";

    private OutboxDeliveryStatus() {
    }
}
