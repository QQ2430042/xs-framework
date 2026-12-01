package com.xsframework.module.authz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RolePermissionRepository extends JpaRepository<RolePermissionEntity, String> {

    List<RolePermissionEntity> findByRoleId(String roleId);

    /**
     * Permission check: does the user hold the permission via any ACTIVE role?
     * All tables carry @TenantId, so Hibernate applies the tenant filter automatically.
     */
    @Query("""
            select count(rp)
            from UserRoleEntity ur
            join RoleEntity r on r.id = ur.roleId
            join RolePermissionEntity rp on rp.roleId = r.id
            join PermissionPointEntity pp on pp.id = rp.permissionPointId
            where ur.userId = :userId
              and r.roleStatus = 'ACTIVE'
              and pp.permissionKey = :permissionKey
              and pp.permissionStatus = 'ACTIVE'
            """)
    long countPermission(@Param("userId") String userId,
                         @Param("permissionKey") String permissionKey);
}
