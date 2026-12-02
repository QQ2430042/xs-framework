package com.xsframework.module.auth;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Runs revocation in an independent transaction so that a replay-detection
 * BusinessException (thrown by the caller) cannot roll back the family revocation.
 */
@Service
public class TokenRevocationService {

    private final RefreshTokenRepository refreshTokenRepository;

    public TokenRevocationService(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void revokeFamily(String tokenFamilyId) {
        List<RefreshTokenEntity> family = refreshTokenRepository.findByTokenFamilyId(tokenFamilyId);
        for (RefreshTokenEntity token : family) {
            if (!token.isRevoked()) {
                token.revoke(null);
            }
        }
        refreshTokenRepository.saveAll(family);
        refreshTokenRepository.flush();
    }
}
