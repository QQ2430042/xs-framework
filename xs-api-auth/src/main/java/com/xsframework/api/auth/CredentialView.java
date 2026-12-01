package com.xsframework.api.auth;

public record CredentialView(
        String authCredentialId,
        String tenantId,
        String userId,
        String authCredentialCode,
        String credentialUsername,
        String credentialStatus
) {
}
