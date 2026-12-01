package com.xsframework.module.auth;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

@Entity
@Table(name = "st_refresh_token")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "refresh_token_id", length = 36, nullable = false))
public class RefreshTokenEntity extends BaseEntity {

    @Column(name = "refresh_token_code", length = 16, nullable = false)
    private String refreshTokenCode;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "auth_credential_id", length = 36, nullable = false)
    private String authCredentialId;

    @Column(name = "token_hash", length = 64, nullable = false)
    private String tokenHash;

    @Column(name = "token_family_id", length = 36, nullable = false)
    private String tokenFamilyId;

    @Column(name = "signing_key_kid", length = 32, nullable = false)
    private String signingKeyKid;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by_token_id", length = 36)
    private String replacedByTokenId;

    protected RefreshTokenEntity() {
    }

    private RefreshTokenEntity(String refreshTokenCode, String userId, String authCredentialId,
                               String tokenHash, String tokenFamilyId, String signingKeyKid,
                               Instant issuedAt, Instant expiresAt) {
        this.refreshTokenCode = refreshTokenCode;
        this.userId = userId;
        this.authCredentialId = authCredentialId;
        this.tokenHash = tokenHash;
        this.tokenFamilyId = tokenFamilyId;
        this.signingKeyKid = signingKeyKid;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
    }

    public static RefreshTokenEntity issue(String refreshTokenCode, String userId, String authCredentialId,
                                           String tokenHash, String tokenFamilyId, String signingKeyKid,
                                           Instant issuedAt, Instant expiresAt) {
        return new RefreshTokenEntity(refreshTokenCode, userId, authCredentialId, tokenHash,
                tokenFamilyId, signingKeyKid, issuedAt, expiresAt);
    }

    public void revoke(String replacedByTokenId) {
        this.revokedAt = Instant.now();
        this.replacedByTokenId = replacedByTokenId;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant now) {
        return expiresAt.isBefore(now);
    }

    public String getRefreshTokenCode() {
        return refreshTokenCode;
    }

    public String getUserId() {
        return userId;
    }

    public String getAuthCredentialId() {
        return authCredentialId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getTokenFamilyId() {
        return tokenFamilyId;
    }

    public String getSigningKeyKid() {
        return signingKeyKid;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getReplacedByTokenId() {
        return replacedByTokenId;
    }
}
