package com.tutorhub.email;

/** Published as an event; delivered only after the surrounding transaction commits. */
public record EmailMessage(String to, String subject, String body) {
}
