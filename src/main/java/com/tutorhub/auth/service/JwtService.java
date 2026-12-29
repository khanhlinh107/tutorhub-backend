package com.tutorhub.auth.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.security.SecureTokens;
import com.tutorhub.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

/** Issues and verifies short-lived HS256 access tokens. */
@Service
public class JwtService {

    public static final String ORG_CLAIM = "org";
    public static final String MEMBERSHIP_CLAIM = "mid";
    public static final String ROLE_CLAIM = "role";

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String ISSUER = "tutorhub";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecurityProperties properties;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtService(SecurityProperties properties) {
        this.properties = properties;
        SecretKey key = new SecretKeySpec(secret(properties).getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(key));
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        this.decoder = nimbus;
    }

    public String issue(CurrentUser user) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.userId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(ROLE_CLAIM, user.role().name());
        if (user.membershipId() != null) {
            claims.claim(ORG_CLAIM, user.orgId().toString()).claim(MEMBERSHIP_CLAIM, user.membershipId().toString());
        }
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    /** @throws org.springframework.security.oauth2.jwt.JwtException when the token is invalid or expired */
    public Jwt verify(String token) {
        return decoder.decode(token);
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
