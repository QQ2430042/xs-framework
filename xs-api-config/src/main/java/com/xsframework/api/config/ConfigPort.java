package com.xsframework.api.config;

import java.util.List;

public interface ConfigPort {
    /** Returns the active config for the current tenant, or null when absent. */
    ConfigView get(String configKey);

    List<ConfigView> list();

    ConfigView upsert(UpsertConfigCommand command);

    void disable(String configItemId);
}
