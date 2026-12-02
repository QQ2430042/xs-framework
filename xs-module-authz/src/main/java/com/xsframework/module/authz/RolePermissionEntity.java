package com.xsframework.module.authz;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Tenant-private binding: role ↔ global permission point. */
@Entity
@Table(name = "st_role_permission")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "role_permission_id", length = 36, nullable = false))
public class RolePermissionEntity extends BaseEntity {

    @Column(name = "role_permission_code", length = 16, nullable = false)
    private String rolePermissionCode;

    @Column(name = "role_id", length = 36, nullable = false)
    private String roleId;

    @Column(name = "permission_point_id", length = 36, nullable = false)
    private String permissionPointId;

    protected RolePermissionEntity() {
    }

    private RolePermissionEntity(String code, String roleId, String permissionPointId) {
        this.rolePermissionCode = code;
        this.roleId = roleId;
        this.permissionPointId = permissionPointId;
    }

    public static RolePermissionEntity create(String code, String roleId, String permissionPointId) {
        return new RolePermissionEntity(code, roleId, permissionPointId);
    }

    public String getRolePermissionCode() { return rolePermissionCode; }
    public String getRoleId() { return roleId; }
    public String getPermissionPointId() { return permissionPointId; }
}
