package com.xsframework.module.authz;

import com.xsframework.api.auth.GrantedPermissionsPort;
import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.PermissionPointView;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * ADR 0015: resolves the permission-key snapshot that the auth domain embeds into access
 * tokens. Implemented in the authz module (which owns the data) but exposed through the
 * pure-Java {@code xs-api-auth} port, so module-auth never depends on module-authz
 * (ArchUnit business-module boundary).
 *
 * <p>Resolution reuses the existing {@link AuthzPort} contract: enumerate ACTIVE global
 * permission points and keep those the user holds in the tenant. The lookup runs on
 * login/refresh, so a grant becomes effective on the next token issue.</p>
 */
@Service
public class GrantedPermissionsService implements GrantedPermissionsPort {

    private final AuthzPort authzPort;

    public GrantedPermissionsService(AuthzPort authzPort) {
        this.authzPort = authzPort;
    }

    @Override
    public List<String> grantedKeys(String userId, String tenantId) {
        return authzPort.listPermissionPoints().stream()
                .map(PermissionPointView::permissionKey)
                .filter(key -> authzPort.hasPermission(userId, tenantId, key))
                .toList();
    }
}
