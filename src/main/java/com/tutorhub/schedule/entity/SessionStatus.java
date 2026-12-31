package com.tutorhub.schedule.entity;

/** HELD means the attendance has been saved. CANCELLED keeps the row, because tuition still counts the session. */
public enum SessionStatus {
    SCHEDULED,
    HELD,
    CANCELLED
}
