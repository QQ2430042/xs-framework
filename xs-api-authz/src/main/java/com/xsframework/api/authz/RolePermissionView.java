package com.xsframework.api.authz;

public record RolePermissionView(
        String rolePermissionId,
        String rolePermissionCode,
        String roleId,
        String permissionPointId
) {
}
