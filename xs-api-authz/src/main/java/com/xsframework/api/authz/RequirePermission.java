package com.xsframework.api.authz;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the permission key required to invoke a controller method.
 * Enforced by AuthorizationInterceptor when a verified AuthPrincipal is present.
 * Pure Java annotation — no Spring dependency (ArchUnit api-layer rule).
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {
    String value();
}
