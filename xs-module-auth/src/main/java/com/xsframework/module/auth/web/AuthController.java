package com.xsframework.module.auth.web;

import com.xsframework.api.auth.AuthPort;
import com.xsframework.api.auth.CreateCredentialCommand;
import com.xsframework.api.auth.CredentialView;
import com.xsframework.api.auth.LoginCommand;
import com.xsframework.api.auth.RefreshCommand;
import com.xsframework.api.auth.RevokeCommand;
import com.xsframework.api.auth.RegisterKeyCommand;
import com.xsframework.api.auth.SigningKeyView;
import com.xsframework.api.auth.TokenView;
import com.xsframework.starter.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthPort authPort;

    public AuthController(AuthPort authPort) {
        this.authPort = authPort;
    }

    @PostMapping("/login")
    @Operation(
            operationId = "login",
            summary = "Authenticate and issue tokens",
            description = "Verifies credentials and issues an access token plus a refresh token."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Authenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid credentials or missing tenant context"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthenticated")
    })
    public ApiResponse<TokenView> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authPort.login(new LoginCommand(request.credentialUsername(), request.password())));
    }

    @PostMapping("/refresh")
    @Operation(
            operationId = "refreshToken",
            summary = "Rotate a refresh token",
            description = "Rotates a valid refresh token and issues a new token pair."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Rotated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid, expired or revoked token")
    })
    public ApiResponse<TokenView> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authPort.refresh(new RefreshCommand(request.refreshToken())));
    }

    @PostMapping("/logout")
    @Operation(
            operationId = "logout",
            summary = "Revoke a refresh token",
            description = "Revokes the presented refresh token."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Revoked"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid token")
    })
    public ApiResponse<Void> logout(@Valid @RequestBody RevokeRequest request) {
        authPort.logout(new RevokeCommand(request.refreshToken()));
        return ApiResponse.ok(null);
    }

    @PostMapping("/credentials")
    @Operation(
            operationId = "createCredential",
            summary = "Create a login credential",
            description = "Creates one credential for a user in the current tenant (bootstrap/admin)."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Conflict or missing tenant context")
    })
    public ApiResponse<CredentialView> createCredential(@Valid @RequestBody CreateCredentialRequest request) {
        return ApiResponse.ok(authPort.createCredential(
                new CreateCredentialCommand(request.userId(), request.credentialUsername(), request.password())));
    }

    @PostMapping("/keys")
    @Operation(
            operationId = "registerSigningKey",
            summary = "Register and rotate to a signing key",
            description = "Registers a configured kid as the ACTIVE key, rotating the previous ACTIVE key."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Unknown kid or conflict")
    })
    public ApiResponse<SigningKeyView> registerKey(@Valid @RequestBody RegisterKeyRequest request) {
        return ApiResponse.ok(authPort.registerSigningKey(
                new RegisterKeyCommand(request.signingKeyKid(), request.signingAlgorithm())));
    }

    public record LoginRequest(@NotBlank String credentialUsername, @NotBlank String password) {
    }

    public record RegisterKeyRequest(@NotBlank String signingKeyKid, String signingAlgorithm) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record RevokeRequest(@NotBlank String refreshToken) {
    }

    public record CreateCredentialRequest(@NotBlank String userId, @NotBlank String credentialUsername, @NotBlank String password) {
    }
}
