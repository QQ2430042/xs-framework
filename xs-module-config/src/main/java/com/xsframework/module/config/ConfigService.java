package com.xsframework.module.config;

import com.xsframework.api.config.ConfigPort;
import com.xsframework.api.config.ConfigView;
import com.xsframework.api.config.UpsertConfigCommand;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ConfigService implements ConfigPort {

    private static final String ITEM_CODE_PREFIX = "CF";

    private final ConfigItemRepository repository;

    public ConfigService(ConfigItemRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public ConfigView get(String configKey) {
        TenantContext.require();
        return repository.findByConfigKey(configKey)
                .filter(ConfigItemEntity::isActive)
                .map(this::toView)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConfigView> list() {
        TenantContext.require();
        return repository.findAllByConfigStatus("ACTIVE").stream().map(this::toView).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ConfigView upsert(UpsertConfigCommand command) {
        TenantContext.require();
        if (command.configKey() == null || command.configKey().isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "configKey is required");
        }
        return repository.findByConfigKey(command.configKey())
                .map(existing -> {
                    existing.update(command.configValue(), normalizeType(command.configType()));
                    return toView(repository.saveAndFlush(existing));
                })
                .orElseGet(() -> {
                    ConfigItemEntity entity = ConfigItemEntity.create(
                            Ids.businessCode(ITEM_CODE_PREFIX),
                            command.configKey(),
                            command.configValue(),
                            normalizeType(command.configType()));
                    return toView(repository.saveAndFlush(entity));
                });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disable(String configItemId) {
        TenantContext.require();
        ConfigItemEntity entity = repository.findById(configItemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        entity.disable();
        repository.saveAndFlush(entity);
    }

    private String normalizeType(String configType) {
        return configType == null || configType.isBlank() ? "STRING" : configType;
    }

    private ConfigView toView(ConfigItemEntity e) {
        return new ConfigView(
                e.getId(),
                e.getConfigItemCode(),
                e.getTenantId(),
                e.getConfigKey(),
                e.getConfigValue(),
                e.getConfigType(),
                e.getConfigStatus());
    }
}
