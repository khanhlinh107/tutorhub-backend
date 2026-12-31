package com.tutorhub.tuition.entity;

/** Only ISSUED invoices are owed. Whether one is paid or overdue follows from its payments and is not stored. */
public enum InvoiceStatus {
    DRAFT,
    ISSUED,
    CANCELLED
}
