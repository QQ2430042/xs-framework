package com.xsframework.api.authz;

public record UserRoleView(
        String userRoleId,
        String userRoleCode,
        String userId,
        String roleId
) {
}
