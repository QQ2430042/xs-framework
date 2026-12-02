package com.xsframework.common;

import java.util.List;

/**
 * Verified identity handed off from the JWT filter to downstream interceptors.
 * Lives in common (pure Java) so module-auth and module-authz can share the
 * request-attribute contract without depending on each other (ArchUnit boundary).
 *
 * <p>ADR 0015: {@code permissions} is the self-contained snapshot read from the token's
 * {@code perms} claim. It is empty for legacy tokens / assemblies where no
 * {@code GrantedPermissionsPort} is present. The enforcement interceptor decides whether to
 * use the snapshot ({@code claims} mode) or query the local authz store ({@code local} mode).</p>
 */
public final class AuthPrincipal {

    public static final String REQUEST_ATTRIBUTE = "xs.auth.principal";

    private AuthPrincipal() {
    }

    /** subject = userId (JWT sub), tenantId = JWT tid, permissions = token perms snapshot. */
    public record Value(String subject, String tenantId, List<String> permissions) {
        public Value(String subject, String tenantId) {
            this(subject, tenantId, List.of());
        }
    }
}
