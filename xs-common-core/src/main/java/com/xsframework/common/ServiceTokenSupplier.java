package com.xsframework.common;

/**
 * ADR 0015 — framework-free seam for machine-to-machine (M2M) authentication between
 * split services. When a business service calls the control plane with no inbound user
 * request (e.g. the scheduled outbox relay), it cannot forward a user JWT. Instead the
 * assembly supplies a short-lived, signed <em>service token</em> for the active tenant.
 *
 * <p>Defined in {@code xs-common-core} so remote adapters (which depend on common but not
 * on any business module) can propagate the header without an ArchUnit boundary breach.
 * Implementations live in {@code xs-module-auth}.</p>
 */
@FunctionalInterface
public interface ServiceTokenSupplier {

    /**
     * @param tenantId the tenant whose context the outbound call runs in
     * @return a compact signed JWT, or {@code null} when no service token can be issued
     *         (e.g. no signing key configured)
     */
    String issue(String tenantId);
}
