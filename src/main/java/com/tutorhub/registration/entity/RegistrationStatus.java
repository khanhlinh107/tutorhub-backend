package com.tutorhub.registration.entity;

public enum RegistrationStatus {
    /** The contact has not opened the emailed link yet; the owner never sees these. */
    UNVERIFIED,
    PENDING,
    WAITLISTED,
    APPROVED,
    REJECTED
}
