package com.xsframework.module.authz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoleRepository extends JpaRepository<RoleEntity, String> {
    List<RoleEntity> findAllByRoleStatus(String roleStatus);
}
