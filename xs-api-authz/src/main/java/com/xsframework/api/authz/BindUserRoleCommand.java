package com.xsframework.api.authz;

/** Binds a user (JWT sub) to a tenant-private role. */
public record BindUserRoleCommand(String userId, String roleId) {
}
