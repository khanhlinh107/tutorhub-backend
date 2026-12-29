package com.tutorhub.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends email in the background after commit, so a mail outage never rolls back a registration and
 * response time does not reveal whether an address exists. Users can request the email again.
 */
@Component
public class EmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(EmailDispatcher.class);

    private final EmailSender sender;

    public EmailDispatcher(EmailSender sender) {
        this.sender = sender;
    }

    @Async
    @TransactionalEventListener
    public void onEmail(EmailMessage message) {
        try {
            sender.send(message);
        } catch (RuntimeException ex) {
            log.error("Could not send email with subject '{}'", message.subject(), ex);
        }
    }
}
