package com.xsframework.api.authz;

import java.util.List;

/** Authorization management + permission check port. */
public interface AuthzPort {

    // ---- permission points (global) ----
    PermissionPointView createPermissionPoint(CreatePermissionPointCommand command);
    List<PermissionPointView> listPermissionPoints();

    // ---- roles (tenant-private) ----
    RoleView createRole(CreateRoleCommand command);
    List<RoleView> listRoles();

    // ---- bindings (tenant-private) ----
    RolePermissionView bindPermission(BindPermissionCommand command);
    List<RolePermissionView> listRolePermissions(String roleId);
    UserRoleView bindUserRole(BindUserRoleCommand command);
    List<UserRoleView> listUserRoles(String userId);

    /**
     * Returns true when the user holds (via any active role) the permission key
     * in the current tenant. Used by the enforcement interceptor.
     */
    boolean hasPermission(String userId, String tenantId, String permissionKey);
}
