package com.xsframework.api.config;

public record ConfigView(
        String configItemId,
        String configItemCode,
        String tenantId,
        String configKey,
        String configValue,
        String configType,
        String configStatus
) {
}
