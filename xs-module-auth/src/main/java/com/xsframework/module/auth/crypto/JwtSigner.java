package com.xsframework.module.auth.crypto;

import com.xsframework.common.BusinessException;
import com.xsframework.common.ErrorCode;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * Minimal HS256 JWT signer/verifier using only the JDK. Zero new dependency.
 * Produces compact JWS: base64url(header).base64url(payload).base64url(signature).
 */
@Component
public class JwtSigner {

    private static final String ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    public record Claims(String subject, String tenantId, String tokenId, Instant expiresAt) {
    }

    public String sign(String subject, String tenantId, String tokenId, String kid,
                       byte[] secret, Instant issuedAt, Instant expiresAt) {
        String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\",\"kid\":\"" + escape(kid) + "\"}";
        String payload = "{\"sub\":\"" + escape(subject) + "\",\"tid\":\"" + escape(tenantId)
                + "\",\"jti\":\"" + escape(tokenId) + "\",\"iat\":" + issuedAt.getEpochSecond()
                + ",\"exp\":" + expiresAt.getEpochSecond() + "}";
        String signingInput = URL_ENCODER.encodeToString(header.getBytes(StandardCharsets.UTF_8))
                + "." + URL_ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = URL_ENCODER.encodeToString(hmac(signingInput, secret));
        return signingInput + "." + signature;
    }

    public String readKid(String token) {
        String[] parts = split(token);
        try {
            String headerJson = new String(URL_DECODER.decode(parts[0]), StandardCharsets.UTF_8);
            String kid = extractStringField(headerJson, "kid");
            if (kid == null || kid.isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token has no kid");
            }
            return kid;
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token header is malformed");
        }
    }

    public Claims verify(String token, byte[] secret) {
        String[] parts = split(token);
        String signingInput = parts[0] + "." + parts[1];
        byte[] providedSignature;
        try {
            providedSignature = URL_DECODER.decode(parts[2]);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token signature is malformed");
        }
        byte[] expectedSignature = hmac(signingInput, secret);
        if (!constantTimeEquals(expectedSignature, providedSignature)) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token signature mismatch");
        }
        try {
            String payloadJson = new String(URL_DECODER.decode(parts[1]), StandardCharsets.UTF_8);
            String subject = extractStringField(payloadJson, "sub");
            String tenantId = extractStringField(payloadJson, "tid");
            String tokenId = extractStringField(payloadJson, "jti");
            long exp = extractLongField(payloadJson, "exp");
            if (subject == null || tenantId == null || tokenId == null) {
                throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token claims are incomplete");
            }
            Instant expiresAt = Instant.ofEpochSecond(exp);
            if (expiresAt.isBefore(Instant.now())) {
                throw new BusinessException(ErrorCode.TOKEN_EXPIRED);
            }
            return new Claims(subject, tenantId, tokenId, expiresAt);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token payload is malformed");
        }
    }

    private String[] split(String token) {
        if (token == null) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token is missing");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "Access token is malformed");
        }
        return parts;
    }

    private byte[] hmac(String data, byte[] secret) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign access token", ex);
        }
    }

    private boolean constantTimeEquals(byte[] left, byte[] right) {
        if (left.length != right.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < left.length; i++) {
            diff |= left[i] ^ right[i];
        }
        return diff == 0;
    }

    private String extractStringField(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker);
        if (start < 0) {
            return null;
        }
        start += marker.length();
        int end = json.indexOf('"', start);
        return end < 0 ? null : json.substring(start, end);
    }

    private long extractLongField(String json, String field) {
        String marker = "\"" + field + "\":";
        int start = json.indexOf(marker);
        if (start < 0) {
            return 0L;
        }
        start += marker.length();
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end)) || json.charAt(end) == '-')) {
            end++;
        }
        return Long.parseLong(json.substring(start, end));
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
