package com.xsframework.api.authz;

public record PermissionPointView(
        String permissionPointId,
        String permissionPointCode,
        String permissionKey,
        String permissionDesc,
        String permissionStatus
) {
}
