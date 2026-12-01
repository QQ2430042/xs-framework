package com.xsframework.module.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AuthCredentialRepository extends JpaRepository<AuthCredentialEntity, String> {
    Optional<AuthCredentialEntity> findByCredentialUsername(String credentialUsername);

    Optional<AuthCredentialEntity> findByUserId(String userId);
}
