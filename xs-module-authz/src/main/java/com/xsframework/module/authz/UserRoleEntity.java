package com.xsframework.module.authz;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Tenant-private binding: user (JWT sub) ↔ role. */
@Entity
@Table(name = "st_user_role")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "user_role_id", length = 36, nullable = false))
public class UserRoleEntity extends BaseEntity {

    @Column(name = "user_role_code", length = 16, nullable = false)
    private String userRoleCode;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "role_id", length = 36, nullable = false)
    private String roleId;

    protected UserRoleEntity() {
    }

    private UserRoleEntity(String code, String userId, String roleId) {
        this.userRoleCode = code;
        this.userId = userId;
        this.roleId = roleId;
    }

    public static UserRoleEntity create(String code, String userId, String roleId) {
        return new UserRoleEntity(code, userId, roleId);
    }

    public String getUserRoleCode() { return userRoleCode; }
    public String getUserId() { return userId; }
    public String getRoleId() { return roleId; }
}
