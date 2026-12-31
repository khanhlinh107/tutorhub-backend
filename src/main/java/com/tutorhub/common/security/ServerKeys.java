package com.tutorhub.common.security;

import com.tutorhub.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Every key of the server comes from APP_JWT_SECRET, so there is only one secret to set and protect. */
@Component
public class ServerKeys {

    private static final Logger log = LoggerFactory.getLogger(ServerKeys.class);
    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey secret;

    public ServerKeys(SecurityProperties properties) {
        this.secret = new SecretKeySpec(secret(properties).getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    /** Signs the access tokens. */
    public SecretKey accessTokens() {
        return secret;
    }

    /** A key for one other purpose. It says nothing about the secret or about keys for other purposes. */
    public SecretKey forPurpose(String purpose) {
        return new SecretKeySpec(sign(secret, purpose.getBytes(StandardCharsets.UTF_8)), ALGORITHM);
    }

    /** HMAC-SHA256 */
    public static byte[] sign(SecretKey key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ALGORITHM + " is not available", ex);
        }
    }

    private static String secret(SecurityProperties properties) {
        String secret = properties.jwtSecret();
        if ((secret == null || secret.isBlank()) && properties.allowGeneratedSecret()) {
            log.warn("APP_JWT_SECRET is empty: using a random key, sessions end when the server restarts");
            return SecureTokens.generate();
        }
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("APP_JWT_SECRET must be set and at least 32 bytes long");
        }
        return secret;
    }
}
