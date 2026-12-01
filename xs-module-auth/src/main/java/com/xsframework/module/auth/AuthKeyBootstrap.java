package com.xsframework.module.auth;

import com.xsframework.api.auth.RegisterKeyCommand;
import com.xsframework.api.auth.SigningKeyView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Idempotently registers the first configured signing key (XS_AUTH_KEYS) as ACTIVE
 * when the auth key table is empty. Key material stays in configuration; only
 * metadata is persisted. Subsequent rotations are done via the /keys endpoint.
 */
@Component
public class AuthKeyBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthKeyBootstrap.class);

    private final AuthKeyRepository authKeyRepository;
    private final AuthService authService;

    @Value("${xs.auth.bootstrap-kid:}")
    private String bootstrapKid;

    public AuthKeyBootstrap(AuthKeyRepository authKeyRepository, AuthService authService) {
        this.authKeyRepository = authKeyRepository;
        this.authService = authService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (bootstrapKid == null || bootstrapKid.isBlank()) {
            return;
        }
        if (authKeyRepository.count() > 0) {
            return;
        }
        SigningKeyView registered = authService.registerSigningKey(
                new RegisterKeyCommand(bootstrapKid, "HS256"));
        log.info("Registered bootstrap signing key kid={} code={}",
                registered.signingKeyKid(), registered.authKeyCode());
    }
}
