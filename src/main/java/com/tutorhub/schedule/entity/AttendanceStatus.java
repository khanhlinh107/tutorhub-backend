package com.tutorhub.schedule.entity;

/** LATE still counts as attending. Only ABSENT_EXCUSED may be made up or deducted from tuition. */
public enum AttendanceStatus {
    PRESENT,
    LATE,
    ABSENT_EXCUSED,
    ABSENT_UNEXCUSED;

    public boolean attended() {
        return this == PRESENT || this == LATE;
    }
}
