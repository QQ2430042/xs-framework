package com.xsframework.module.auth;

import com.xsframework.api.audit.AuditPort;
import com.xsframework.api.audit.RecordAuditCommand;
import com.xsframework.api.auth.AuthPort;
import com.xsframework.api.auth.CreateCredentialCommand;
import com.xsframework.api.auth.CredentialView;
import com.xsframework.api.auth.GrantedPermissionsPort;
import com.xsframework.api.auth.LoginCommand;
import com.xsframework.api.auth.RefreshCommand;
import com.xsframework.api.auth.RevokeCommand;
import com.xsframework.api.auth.SigningKeyView;
import com.xsframework.api.auth.RegisterKeyCommand;
import com.xsframework.api.auth.TokenView;
import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import com.xsframework.common.Ids;
import com.xsframework.common.TenantContext;
import com.xsframework.module.auth.crypto.JwtSigner;
import com.xsframework.module.auth.crypto.PasswordHasher;
import com.xsframework.module.auth.crypto.SigningKeyProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;

@Service
public class AuthService implements AuthPort {

    private static final String TOKEN_TYPE = "Bearer";
    private static final String CREDENTIAL_PREFIX = "AC";
    private static final String REFRESH_CODE_PREFIX = "RT";
    private static final String KEY_CODE_PREFIX = "AK";

    private final AuthCredentialRepository credentialRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthKeyRepository authKeyRepository;
    private final PasswordHasher passwordHasher;
    private final SigningKeyProvider signingKeyProvider;
    private final JwtSigner jwtSigner;
    private final TokenRevocationService tokenRevocationService;
    private final ObjectProvider<AuditPort> auditPort;
    private final ObjectProvider<GrantedPermissionsPort> grantedPermissionsPort;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${xs.auth.access-token-ttl-seconds:900}")
    private long accessTokenTtlSeconds;

    @Value("${xs.auth.refresh-token-ttl-days:7}")
    private long refreshTokenTtlDays;

    public AuthService(AuthCredentialRepository credentialRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       AuthKeyRepository authKeyRepository,
                       PasswordHasher passwordHasher,
                       SigningKeyProvider signingKeyProvider,
                       JwtSigner jwtSigner,
                       TokenRevocationService tokenRevocationService,
                       ObjectProvider<AuditPort> auditPort,
                       ObjectProvider<GrantedPermissionsPort> grantedPermissionsPort) {
        this.credentialRepository = credentialRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.authKeyRepository = authKeyRepository;
        this.passwordHasher = passwordHasher;
        this.signingKeyProvider = signingKeyProvider;
        this.jwtSigner = jwtSigner;
        this.tokenRevocationService = tokenRevocationService;
        this.auditPort = auditPort;
        this.grantedPermissionsPort = grantedPermissionsPort;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenView login(LoginCommand command) {
        TenantContext.require();
        AuthCredentialEntity credential = credentialRepository
                .findByCredentialUsername(command.credentialUsername())
                .filter(AuthCredentialEntity::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));
        if (!passwordHasher.matches(command.password(), credential.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        TokenView tokens = issueTokenPair(credential, Ids.uuid());
        recordAudit("AUTH_LOGIN", credential.getUserId(), credential.getCredentialUsername(), "SUCCESS");
        return tokens;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenView refresh(RefreshCommand command) {
        TenantContext.require();
        String tokenHash = sha256(command.refreshToken());
        RefreshTokenEntity current = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN, "Refresh token not found"));

        if (current.isRevoked()) {
            tokenRevocationService.revokeFamily(current.getTokenFamilyId());
            throw new BusinessException(ErrorCode.TOKEN_REVOKED);
        }
        if (current.isExpired(Instant.now())) {
            throw new BusinessException(ErrorCode.TOKEN_EXPIRED, "Refresh token is expired");
        }

        AuthCredentialEntity credential = credentialRepository.findById(current.getAuthCredentialId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));
        TokenView tokens = issueTokenPair(credential, current.getTokenFamilyId());

        String newTokenHash = sha256(tokens.refreshToken());
        RefreshTokenEntity replacement = refreshTokenRepository.findByTokenHash(newTokenHash)
                .orElseThrow(() -> new IllegalStateException("Newly issued refresh token not found"));
        current.revoke(replacement.getId());
        refreshTokenRepository.saveAndFlush(current);
        return tokens;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void logout(RevokeCommand command) {
        TenantContext.require();
        String tokenHash = sha256(command.refreshToken());
        RefreshTokenEntity token = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN, "Refresh token not found"));
        if (!token.isRevoked()) {
            token.revoke(null);
            refreshTokenRepository.saveAndFlush(token);
        }
        recordAudit("AUTH_LOGOUT", token.getUserId(), null, "SUCCESS");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CredentialView createCredential(CreateCredentialCommand command) {
        TenantContext.require();
        if (credentialRepository.findByCredentialUsername(command.credentialUsername()).isPresent()
                || credentialRepository.findByUserId(command.userId()).isPresent()) {
            throw new BusinessException(ErrorCode.CREDENTIAL_CONFLICT);
        }
        String passwordHash = passwordHasher.hash(command.password());
        AuthCredentialEntity entity = AuthCredentialEntity.create(
                Ids.businessCode(CREDENTIAL_PREFIX),
                command.userId(),
                command.credentialUsername(),
                passwordHash);
        AuthCredentialEntity saved = credentialRepository.saveAndFlush(entity);
        return toCredentialView(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SigningKeyView registerSigningKey(RegisterKeyCommand command) {
        if (!signingKeyProvider.hasKey(command.signingKeyKid())) {
            throw new BusinessException(ErrorCode.SIGNING_KEY_UNAVAILABLE,
                    "No secret configured for kid: " + command.signingKeyKid());
        }
        if (authKeyRepository.findBySigningKeyKid(command.signingKeyKid()).isPresent()) {
            throw new BusinessException(ErrorCode.CREDENTIAL_CONFLICT, "Signing key kid already registered");
        }
        authKeyRepository.findFirstByKeyStatus("ACTIVE").ifPresent(AuthKeyEntity::rotate);
        String algorithm = command.signingAlgorithm() == null || command.signingAlgorithm().isBlank()
                ? "HS256" : command.signingAlgorithm();
        AuthKeyEntity key = AuthKeyEntity.activate(
                Ids.businessCode(KEY_CODE_PREFIX), command.signingKeyKid(), algorithm, Instant.now());
        AuthKeyEntity saved = authKeyRepository.saveAndFlush(key);
        return toSigningKeyView(saved);
    }

    private SigningKeyView toSigningKeyView(AuthKeyEntity entity) {
        return new SigningKeyView(
                entity.getId(),
                entity.getAuthKeyCode(),
                entity.getSigningKeyKid(),
                entity.getSigningAlgorithm(),
                entity.getKeyStatus(),
                entity.getActivatedAt(),
                entity.getRetiredAt());
    }

    private TokenView issueTokenPair(AuthCredentialEntity credential, String familyId) {
        AuthKeyEntity key = authKeyRepository.findFirstByKeyStatus("ACTIVE")
                .orElseThrow(() -> new BusinessException(ErrorCode.SIGNING_KEY_NOT_FOUND));
        if (!key.canVerify() || !signingKeyProvider.hasKey(key.getSigningKeyKid())) {
            throw new BusinessException(ErrorCode.SIGNING_KEY_UNAVAILABLE);
        }

        String userId = credential.getUserId();
        String tenantId = credential.getTenantId();
        String jti = Ids.uuid();
        Instant now = Instant.now();
        Instant accessExpiry = now.plusSeconds(accessTokenTtlSeconds);
        // ADR 0015: embed a self-contained permission snapshot when the authz port is
        // assembled. ObjectProvider keeps xs-app-auth (auth-only) usable with an empty
        // snapshot; login and refresh both re-resolve, so a grant takes effect on re-login.
        GrantedPermissionsPort permissionsPort = grantedPermissionsPort.getIfAvailable();
        List<String> permissions = permissionsPort == null
                ? List.of()
                : permissionsPort.grantedKeys(userId, tenantId);
        String accessToken = jwtSigner.sign(userId, tenantId, jti, key.getSigningKeyKid(),
                signingKeyProvider.requireKey(key.getSigningKeyKid()), now, accessExpiry, permissions);

        String rawRefreshToken = newRefreshToken();
        String refreshTokenHash = sha256(rawRefreshToken);
        Instant refreshExpiry = now.plus(refreshTokenTtlDays, ChronoUnit.DAYS);
        RefreshTokenEntity refreshEntity = RefreshTokenEntity.issue(
                Ids.businessCode(REFRESH_CODE_PREFIX),
                userId,
                credential.getId(),
                refreshTokenHash,
                familyId,
                key.getSigningKeyKid(),
                now,
                refreshExpiry);
        refreshTokenRepository.saveAndFlush(refreshEntity);

        return new TokenView(accessToken, rawRefreshToken, TOKEN_TYPE, accessTokenTtlSeconds,
                key.getSigningKeyKid());
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private CredentialView toCredentialView(AuthCredentialEntity entity) {
        return new CredentialView(
                entity.getId(),
                entity.getTenantId(),
                entity.getUserId(),
                entity.getAuthCredentialCode(),
                entity.getCredentialUsername(),
                entity.getCredentialStatus());
    }

    private void recordAudit(String actionCode, String targetId, String actorCode, String outcome) {
        AuditPort port = auditPort.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            port.record(new RecordAuditCommand(
                    TenantContext.get(), null, actorCode, "SYSTEM", actionCode,
                    "AUTH", targetId, outcome, null, null));
        } catch (RuntimeException ignored) {
            // Audit is best-effort; never fail the business operation.
        }
    }
}
