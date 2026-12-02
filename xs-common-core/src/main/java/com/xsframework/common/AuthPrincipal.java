package com.xsframework.common;

/**
 * Verified identity handed off from the JWT filter to downstream interceptors.
 * Lives in common (pure Java) so module-auth and module-authz can share the
 * request-attribute contract without depending on each other (ArchUnit boundary).
 */
public final class AuthPrincipal {

    public static final String REQUEST_ATTRIBUTE = "xs.auth.principal";

    private AuthPrincipal() {
    }

    /** subject = userId (JWT sub), tenantId = JWT tid. */
    public record Value(String subject, String tenantId) {
    }
}
