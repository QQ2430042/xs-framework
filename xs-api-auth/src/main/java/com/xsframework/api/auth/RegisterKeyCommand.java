package com.xsframework.api.auth;

public record RegisterKeyCommand(String signingKeyKid, String signingAlgorithm) {
}
