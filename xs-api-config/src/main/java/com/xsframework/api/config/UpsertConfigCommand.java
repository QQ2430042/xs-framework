package com.xsframework.api.config;

/** Upsert one tenant-scoped configuration item. */
public record UpsertConfigCommand(
        String configKey,
        String configValue,
        String configType
) {
}
