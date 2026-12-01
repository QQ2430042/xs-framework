package com.xsframework.api.auth;

public record CreateCredentialCommand(String userId, String credentialUsername, String password) {
}
