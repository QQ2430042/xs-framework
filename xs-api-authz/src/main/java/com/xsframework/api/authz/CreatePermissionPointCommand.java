package com.xsframework.api.authz;

/** Creates a global permission-point definition. */
public record CreatePermissionPointCommand(
        String permissionKey,
        String permissionDesc
) {
}
