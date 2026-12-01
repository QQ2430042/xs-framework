package com.xsframework.api.authz;

public record RoleView(
        String roleId,
        String roleCode,
        String tenantId,
        String roleName,
        String roleStatus
) {
}
