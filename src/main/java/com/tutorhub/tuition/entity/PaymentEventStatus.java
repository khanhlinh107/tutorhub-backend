package com.tutorhub.tuition.entity;

public enum PaymentEventStatus {
    /** Some of the money does not belong to an invoice yet; the owner decides. */
    PENDING,
    /** All of it is recorded for invoices. */
    MATCHED,
    /** Not tuition, already recorded by hand, or given back. */
    REJECTED
}
