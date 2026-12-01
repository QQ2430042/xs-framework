package com.xsframework.api.outbox;

/** Outcome of one relay batch. */
public record OutboxDispatchResult(
        int claimedCount,
        int publishedCount,
        int retriedCount,
        int failedCount
) {
}
