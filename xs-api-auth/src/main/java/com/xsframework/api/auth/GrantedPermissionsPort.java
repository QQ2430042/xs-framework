package com.xsframework.api.auth;

import java.util.List;

/**
 * Optional port used by the auth domain when it issues an access token: resolves the
 * permission keys granted to a user in a tenant so the token can carry a self-contained
 * authorization snapshot (ADR 0015).
 *
 * <p>This lives in the pure-Java auth API so that the auth module never depends on the
 * authz module (ArchUnit business-module boundary). The authz module supplies the
 * implementation; when no implementation is assembled the token is issued with an empty
 * snapshot and the enforcement interceptor falls back to its local check.</p>
 */
public interface GrantedPermissionsPort {

    /**
     * @return active permission keys held by the user in the given tenant; never null
     */
    List<String> grantedKeys(String userId, String tenantId);
}
