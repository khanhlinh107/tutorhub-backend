package com.tutorhub.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Prints the email, including its one-time link, instead of sending it: for local development and for a demo server
 * without a mail account. Whoever reads the log can use the links, so never choose this with real users.
 */
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log")
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    @Override
    public void send(EmailMessage message) {
        log.info("[DEV EMAIL] to={} subject={}\n{}", message.to(), message.subject(), message.body());
    }
}
