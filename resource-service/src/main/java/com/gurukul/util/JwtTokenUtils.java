package com.gurukul.util;

import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Lightweight HS256 JWT signer for WBO Whiteboard and Jitsi Meet room tokens.
 */
public final class JwtTokenUtils {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Base64.Encoder B64_URL = Base64.getUrlEncoder().withoutPadding();

    private JwtTokenUtils() {
    }

    public static String signHs256(Map<String, Object> claims, String secret) {
        try {
            String header = B64_URL.encodeToString(
                    MAPPER.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            String payload = B64_URL.encodeToString(MAPPER.writeValueAsBytes(claims));
            String signingInput = header + "." + payload;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = B64_URL.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign HS256 JWT token", ex);
        }
    }
}
