package com.xsframework.module.authz;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Tenant-private role. */
@Entity
@Table(name = "st_role")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "role_id", length = 36, nullable = false))
public class RoleEntity extends BaseEntity {

    @Column(name = "role_code", length = 16, nullable = false)
    private String roleCode;

    @Column(name = "role_name", length = 64, nullable = false)
    private String roleName;

    @Column(name = "role_status", length = 16, nullable = false)
    private String roleStatus;

    protected RoleEntity() {
    }

    private RoleEntity(String roleCode, String roleName) {
        this.roleCode = roleCode;
        this.roleName = roleName;
        this.roleStatus = "ACTIVE";
    }

    public static RoleEntity create(String roleCode, String roleName) {
        return new RoleEntity(roleCode, roleName);
    }

    public String getRoleCode() { return roleCode; }
    public String getRoleName() { return roleName; }
    public String getRoleStatus() { return roleStatus; }
    public boolean isActive() { return "ACTIVE".equals(roleStatus); }
}
