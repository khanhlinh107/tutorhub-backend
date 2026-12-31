package com.tutorhub.tuition.entity;

/** Only CONFIRMED payments reduce what is owed. A payment recorded by mistake is cancelled, never deleted. */
public enum PaymentStatus {
    CONFIRMED,
    CANCELLED
}
