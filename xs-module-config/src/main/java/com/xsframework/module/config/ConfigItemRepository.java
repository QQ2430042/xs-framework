package com.xsframework.module.config;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConfigItemRepository extends JpaRepository<ConfigItemEntity, String> {
    Optional<ConfigItemEntity> findByConfigKey(String configKey);

    List<ConfigItemEntity> findAllByConfigStatus(String configStatus);
}
