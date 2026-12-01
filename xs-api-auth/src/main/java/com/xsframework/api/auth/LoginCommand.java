package com.xsframework.api.auth;

public record LoginCommand(String credentialUsername, String password) {
}
