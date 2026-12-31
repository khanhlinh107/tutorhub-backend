package com.tutorhub.tuition.entity;

import java.time.LocalDate;

/**
 * One lesson as it was calculated for an invoice.
 *
 * @param date the planned day, which decides the month even when the lesson was moved
 * @param madeUpOn the day the student made it up, or null
 */
public record InvoiceLesson(LocalDate date, LessonOutcome outcome, LocalDate madeUpOn, boolean charged) {
}
