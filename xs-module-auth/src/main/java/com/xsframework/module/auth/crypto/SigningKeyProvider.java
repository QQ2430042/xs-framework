package com.xsframework.module.auth.crypto;

import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Resolves HMAC secrets from the XS_AUTH_KEYS environment variable.
 * Format: "kid1=base64urlSecret1,kid2=base64urlSecret2".
 * No key material is persisted in the database.
 */
@Component
public class SigningKeyProvider {

    private final Map<String, byte[]> keysByKid = new HashMap<>();

    public SigningKeyProvider(@Value("${xs.auth.signing-keys:}") String signingKeys) {
        if (signingKeys == null || signingKeys.isBlank()) {
            return;
        }
        for (String entry : signingKeys.split(",")) {
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int sep = trimmed.indexOf('=');
            if (sep <= 0 || sep == trimmed.length() - 1) {
                continue;
            }
            String kid = trimmed.substring(0, sep).trim();
            String secret = trimmed.substring(sep + 1).trim();
            try {
                keysByKid.put(kid, Base64.getUrlDecoder().decode(secret));
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Invalid base64url secret for signing key: " + kid, ex);
            }
        }
    }

    public boolean hasKey(String kid) {
        return keysByKid.containsKey(kid);
    }

    /**
     * ADR 0015: the first configured kid, used by the service-token issuer so a split
     * service can sign an M2M token without an active DB-registered key row. Deterministic
     * (sorted) so reloads pick the same kid.
     */
    public String firstKid() {
        return keysByKid.keySet().stream().sorted().findFirst().orElse(null);
    }

    public byte[] requireKey(String kid) {
        byte[] key = keysByKid.get(kid);
        if (key == null) {
            throw new BusinessException(ErrorCode.SIGNING_KEY_UNAVAILABLE,
                    "No signing secret configured for kid: " + kid);
        }
        return key;
    }
}
