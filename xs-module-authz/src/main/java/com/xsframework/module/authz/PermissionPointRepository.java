package com.xsframework.module.authz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PermissionPointRepository extends JpaRepository<PermissionPointEntity, String> {
    Optional<PermissionPointEntity> findByPermissionKey(String permissionKey);

    List<PermissionPointEntity> findAllByPermissionStatus(String permissionStatus);
}
