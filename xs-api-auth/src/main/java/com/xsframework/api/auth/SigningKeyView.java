package com.xsframework.api.auth;

import java.time.Instant;

public record SigningKeyView(
        String authKeyId,
        String authKeyCode,
        String signingKeyKid,
        String signingAlgorithm,
        String keyStatus,
        Instant activatedAt,
        Instant retiredAt
) {
}
