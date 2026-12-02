package com.xsframework.it;

import com.xsframework.common.BusinessException;
import com.xsframework.module.auth.crypto.JwtSigner;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADR 0015 — pure unit coverage of the self-contained perms claim round-trip.
 * No Spring context: JwtSigner is a plain JDK class.
 */
class JwtPermissionSnapshotTest {

    private static final byte[] SECRET = "secret-for-test-only-32-bytes".getBytes(StandardCharsets.UTF_8);
    private static final String KID = "unit-kid";
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final JwtSigner signer = new JwtSigner();

    @Test
    void permissionsRoundTripThroughTheToken() {
        Instant now = Instant.now();
        String token = signer.sign("user-1", "tenant-a", "jti-1", KID, SECRET,
                now, now.plus(15, ChronoUnit.MINUTES),
                List.of("order:create", "order:pay", "outbox:read"));

        JwtSigner.Claims claims = signer.verify(token, SECRET);
        assertEquals("user-1", claims.subject());
        assertEquals("tenant-a", claims.tenantId());
        assertEquals(List.of("order:create", "order:pay", "outbox:read"), claims.permissions());
    }

    @Test
    void legacySevenArgSignHasNoSnapshotAndStaysVerifiable() {
        Instant now = Instant.now();
        // The pre-ADR-0015 signature must remain byte-compatible: no perms claim at all.
        String legacy = signer.sign("user-2", "tenant-b", "jti-2", KID, SECRET,
                now, now.plus(15, ChronoUnit.MINUTES));

        String payload = decodePayload(legacy);
        assertTrue(!payload.contains("perms"), "legacy token must not carry a perms claim");

        JwtSigner.Claims claims = signer.verify(legacy, SECRET);
        assertEquals(List.of(), claims.permissions());
        assertEquals("user-2", claims.subject());
    }

    @Test
    void emptyPermissionListProducesNoClaim() {
        Instant now = Instant.now();
        String token = signer.sign("user-3", "tenant-c", "jti-3", KID, SECRET,
                now, now.plus(15, ChronoUnit.MINUTES), List.of());
        assertTrue(!decodePayload(token).contains("perms"));
        assertEquals(List.of(), signer.verify(token, SECRET).permissions());
    }

    @Test
    void claimedPermissionsAreSignatureProtected() {
        Instant now = Instant.now();
        String token = signer.sign("user-4", "tenant-d", "jti-4", KID, SECRET,
                now, now.plus(15, ChronoUnit.MINUTES), List.of("order:create"));

        // Tamper with the payload (add a permission) without re-signing.
        String[] parts = token.split("\\.", -1);
        String forgedPayload = new String(DECODER.decode(parts[1]), StandardCharsets.UTF_8)
                .replace("order:create", "order:create,order:cancel");
        String forged = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(forgedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        BusinessException ex = assertThrows(BusinessException.class,
                () -> signer.verify(forged, SECRET));
        assertEquals("INVALID_TOKEN", ex.errorCode().code());
    }

    private String decodePayload(String token) {
        return new String(DECODER.decode(token.split("\\.", -1)[1]), StandardCharsets.UTF_8);
    }
}
