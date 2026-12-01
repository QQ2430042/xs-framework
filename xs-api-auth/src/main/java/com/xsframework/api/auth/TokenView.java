package com.xsframework.api.auth;

public record TokenView(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        String signingKeyKid
) {
}
