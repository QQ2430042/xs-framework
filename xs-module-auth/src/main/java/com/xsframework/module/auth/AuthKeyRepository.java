package com.xsframework.module.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AuthKeyRepository extends JpaRepository<AuthKeyEntity, String> {
    Optional<AuthKeyEntity> findBySigningKeyKid(String signingKeyKid);

    Optional<AuthKeyEntity> findFirstByKeyStatus(String keyStatus);
}
