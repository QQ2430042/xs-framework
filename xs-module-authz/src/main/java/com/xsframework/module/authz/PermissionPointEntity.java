package com.xsframework.module.authz;

import com.xsframework.starter.data.GlobalEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Global permission-point dictionary; shared by all tenants (control plane). */
@Entity
@Table(name = "st_permission_point")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "permission_point_id", length = 36, nullable = false))
public class PermissionPointEntity extends GlobalEntity {

    @Column(name = "permission_point_code", length = 16, nullable = false)
    private String permissionPointCode;

    @Column(name = "permission_key", length = 64, nullable = false)
    private String permissionKey;

    @Column(name = "permission_desc", length = 255)
    private String permissionDesc;

    @Column(name = "permission_status", length = 16, nullable = false)
    private String permissionStatus;

    protected PermissionPointEntity() {
    }

    private PermissionPointEntity(String permissionPointCode, String permissionKey,
                                  String permissionDesc) {
        this.permissionPointCode = permissionPointCode;
        this.permissionKey = permissionKey;
        this.permissionDesc = permissionDesc;
        this.permissionStatus = "ACTIVE";
    }

    public static PermissionPointEntity create(String code, String key, String desc) {
        return new PermissionPointEntity(code, key, desc);
    }

    public String getPermissionPointCode() { return permissionPointCode; }
    public String getPermissionKey() { return permissionKey; }
    public String getPermissionDesc() { return permissionDesc; }
    public String getPermissionStatus() { return permissionStatus; }
    public boolean isActive() { return "ACTIVE".equals(permissionStatus); }
}
