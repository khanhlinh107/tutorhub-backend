package com.tutorhub.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code mode} is "log" (local development) or "smtp". */
@ConfigurationProperties("app.mail")
public record EmailProperties(String mode, String from) {
}
