package com.xsframework.api.auth;

public interface AuthPort {
    TokenView login(LoginCommand command);

    TokenView refresh(RefreshCommand command);

    void logout(RevokeCommand command);

    CredentialView createCredential(CreateCredentialCommand command);

    SigningKeyView registerSigningKey(RegisterKeyCommand command);
}
