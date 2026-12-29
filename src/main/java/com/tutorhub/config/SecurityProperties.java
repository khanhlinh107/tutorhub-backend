package com.tutorhub.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security")
public record SecurityProperties(String jwtSecret, boolean allowGeneratedSecret, Duration accessTokenTtl,
        Duration refreshTokenTtl, boolean cookieSecure) {
}
