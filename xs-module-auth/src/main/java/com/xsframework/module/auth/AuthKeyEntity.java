package com.xsframework.module.auth;

import com.xsframework.starter.data.GlobalEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

@Entity
@Table(name = "st_auth_key")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "auth_key_id", length = 36, nullable = false))
public class AuthKeyEntity extends GlobalEntity {

    @Column(name = "auth_key_code", length = 16, nullable = false)
    private String authKeyCode;

    @Column(name = "signing_key_kid", length = 32, nullable = false, unique = true)
    private String signingKeyKid;

    @Column(name = "signing_algorithm", length = 16, nullable = false)
    private String signingAlgorithm;

    @Column(name = "key_status", length = 16, nullable = false)
    private String keyStatus;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "retired_at")
    private Instant retiredAt;

    protected AuthKeyEntity() {
    }

    private AuthKeyEntity(String authKeyCode, String signingKeyKid, String signingAlgorithm,
                          String keyStatus, Instant activatedAt) {
        this.authKeyCode = authKeyCode;
        this.signingKeyKid = signingKeyKid;
        this.signingAlgorithm = signingAlgorithm;
        this.keyStatus = keyStatus;
        this.activatedAt = activatedAt;
    }

    public static AuthKeyEntity activate(String authKeyCode, String signingKeyKid,
                                         String signingAlgorithm, Instant activatedAt) {
        return new AuthKeyEntity(authKeyCode, signingKeyKid, signingAlgorithm, "ACTIVE", activatedAt);
    }

    public void rotate() {
        this.keyStatus = "ROTATED";
        this.retiredAt = Instant.now();
    }

    public boolean isActive() {
        return "ACTIVE".equals(keyStatus);
    }

    public boolean canVerify() {
        return "ACTIVE".equals(keyStatus) || "ROTATED".equals(keyStatus);
    }

    public String getAuthKeyCode() {
        return authKeyCode;
    }

    public String getSigningKeyKid() {
        return signingKeyKid;
    }

    public String getSigningAlgorithm() {
        return signingAlgorithm;
    }

    public String getKeyStatus() {
        return keyStatus;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }

    public Instant getRetiredAt() {
        return retiredAt;
    }
}
