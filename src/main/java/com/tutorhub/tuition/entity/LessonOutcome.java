package com.tutorhub.tuition.entity;

/** What happened to a lesson for one student: their attendance, or CANCELLED when the class cancelled it. */
public enum LessonOutcome {
    PRESENT,
    LATE,
    ABSENT_EXCUSED,
    ABSENT_UNEXCUSED,
    CANCELLED
}
