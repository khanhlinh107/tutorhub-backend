package com.tutorhub.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Local development only: prints the email, including its one-time link. The prod profile always uses SMTP. */
@Component
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "log")
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    @Override
    public void send(EmailMessage message) {
        log.info("[DEV EMAIL] to={} subject={}\n{}", message.to(), message.subject(), message.body());
    }
}
