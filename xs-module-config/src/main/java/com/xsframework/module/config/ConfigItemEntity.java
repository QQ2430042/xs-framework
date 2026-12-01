package com.xsframework.module.config;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Tenant-private configuration item; tenant_id is supplied by BaseEntity/@TenantId. */
@Entity
@Table(name = "st_config_item")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "config_item_id", length = 36, nullable = false))
public class ConfigItemEntity extends BaseEntity {

    @Column(name = "config_item_code", length = 16, nullable = false)
    private String configItemCode;

    @Column(name = "config_key", length = 128, nullable = false)
    private String configKey;

    @Lob
    @Column(name = "config_value")
    private String configValue;

    @Column(name = "config_type", length = 16, nullable = false)
    private String configType;

    @Column(name = "config_status", length = 16, nullable = false)
    private String configStatus;

    protected ConfigItemEntity() {
    }

    private ConfigItemEntity(String configItemCode, String configKey, String configValue, String configType) {
        this.configItemCode = configItemCode;
        this.configKey = configKey;
        this.configValue = configValue;
        this.configType = configType;
        this.configStatus = "ACTIVE";
    }

    public static ConfigItemEntity create(String configItemCode, String configKey, String configValue, String configType) {
        return new ConfigItemEntity(configItemCode, configKey, configValue, configType);
    }

    public void update(String configValue, String configType) {
        this.configValue = configValue;
        this.configType = configType;
    }

    public void disable() {
        this.configStatus = "DISABLED";
    }

    public String getConfigItemCode() { return configItemCode; }
    public String getConfigKey() { return configKey; }
    public String getConfigValue() { return configValue; }
    public String getConfigType() { return configType; }
    public String getConfigStatus() { return configStatus; }
    public boolean isActive() { return "ACTIVE".equals(configStatus); }
}
