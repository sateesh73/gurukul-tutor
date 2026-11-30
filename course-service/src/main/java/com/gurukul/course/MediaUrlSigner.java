package com.gurukul.course;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

/**
 * Generates and verifies HMAC-SHA256 signed URLs for lesson video streaming.
 */
@Component
public class MediaUrlSigner {

    private static final String HMAC_ALG = "HmacSHA256";
    private final byte[] secretBytes;
    private final long defaultTtlSeconds;

    public MediaUrlSigner(
            @Value("${app.media.signing-secret:gurukul-dev-media-signing-secret-change-me}") String secret,
            @Value("${app.media.url-ttl-seconds:900}") long defaultTtlSeconds) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    public String sign(String mediaPath) {
        long expires = Instant.now().getEpochSecond() + defaultTtlSeconds;
        return sign(mediaPath, expires);
    }

    public String sign(String mediaPath, long expiresEpochSeconds) {
        String signature = computeSignature(mediaPath, expiresEpochSeconds);
        String separator = mediaPath.contains("?") ? "&" : "?";
        return mediaPath + separator + "expires=" + expiresEpochSeconds + "&sig=" + signature;
    }

    public boolean verify(String mediaPath, long expiresEpochSeconds, String providedSignature) {
        if (!StringUtils.hasText(mediaPath) || !StringUtils.hasText(providedSignature)) {
            return false;
        }
        if (Instant.now().getEpochSecond() > expiresEpochSeconds) {
            return false;
        }
        String expected = computeSignature(mediaPath, expiresEpochSeconds);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                providedSignature.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String computeSignature(String mediaPath, long expiresEpochSeconds) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] rawHmac = mac.doFinal((mediaPath + ":" + expiresEpochSeconds).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(rawHmac);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to compute media URL HMAC signature", e);
        }
    }
}
