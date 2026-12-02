package com.xsframework.starter.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Tunables for the relay state machine. Defaults are safe for dev and tests. */
@ConfigurationProperties(prefix = "xs.outbox")
public class OutboxProperties {

    /** Attempts (including the first) before an event is marked FAILED. */
    private int maxDeliveryAttempts = 3;

    /** Backoff applied after a failed attempt, in seconds. */
    private long retryBackoffSeconds = 30;

    /** Maximum rows claimed per dispatch call. */
    private int dispatchBatchSize = 50;

    public int getMaxDeliveryAttempts() {
        return maxDeliveryAttempts;
    }

    public void setMaxDeliveryAttempts(int maxDeliveryAttempts) {
        this.maxDeliveryAttempts = maxDeliveryAttempts;
    }

    public long getRetryBackoffSeconds() {
        return retryBackoffSeconds;
    }

    public void setRetryBackoffSeconds(long retryBackoffSeconds) {
        this.retryBackoffSeconds = retryBackoffSeconds;
    }

    public int getDispatchBatchSize() {
        return dispatchBatchSize;
    }

    public void setDispatchBatchSize(int dispatchBatchSize) {
        this.dispatchBatchSize = dispatchBatchSize;
    }
}
