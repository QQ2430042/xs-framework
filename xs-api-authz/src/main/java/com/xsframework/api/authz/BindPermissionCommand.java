package com.xsframework.api.authz;

/** Binds a global permission point to a tenant-private role. */
public record BindPermissionCommand(String roleId, String permissionPointId) {
}
