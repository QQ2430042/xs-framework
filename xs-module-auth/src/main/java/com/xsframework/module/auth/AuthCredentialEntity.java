package com.xsframework.module.auth;

import com.xsframework.starter.data.BaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

@Entity
@Table(name = "st_auth_credential")
@SQLRestriction("deleted_flag = false")
@AttributeOverride(name = "id", column = @Column(name = "auth_credential_id", length = 36, nullable = false))
public class AuthCredentialEntity extends BaseEntity {

    @Column(name = "auth_credential_code", length = 16, nullable = false)
    private String authCredentialCode;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "credential_username", length = 64, nullable = false)
    private String credentialUsername;

    @Column(name = "password_hash", length = 255, nullable = false)
    private String passwordHash;

    @Column(name = "credential_status", length = 16, nullable = false)
    private String credentialStatus;

    protected AuthCredentialEntity() {
    }

    private AuthCredentialEntity(String authCredentialCode, String userId,
                                 String credentialUsername, String passwordHash, String credentialStatus) {
        this.authCredentialCode = authCredentialCode;
        this.userId = userId;
        this.credentialUsername = credentialUsername;
        this.passwordHash = passwordHash;
        this.credentialStatus = credentialStatus;
    }

    public static AuthCredentialEntity create(String authCredentialCode, String userId,
                                               String credentialUsername, String passwordHash) {
        return new AuthCredentialEntity(authCredentialCode, userId, credentialUsername, passwordHash, "ACTIVE");
    }

    public String getAuthCredentialCode() {
        return authCredentialCode;
    }

    public String getUserId() {
        return userId;
    }

    public String getCredentialUsername() {
        return credentialUsername;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getCredentialStatus() {
        return credentialStatus;
    }

    public boolean isActive() {
        return "ACTIVE".equals(credentialStatus);
    }

    public void suspend() {
        this.credentialStatus = "SUSPENDED";
    }
}
