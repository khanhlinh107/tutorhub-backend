package com.tutorhub.tuition.entity;

import com.tutorhub.studyclass.entity.Discount;
import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the amount of one invoice follows from. See docs/design/tuition.md.
 *
 * @param lessonCount lessons of the class in the month (N); {@code lessons} only has the student's own
 */
public record Calculation(FeeTerms terms, Discount discount, int lessonCount, List<InvoiceLesson> lessons,
        BigDecimal tuition, BigDecimal discountAmount, List<Adjustment> adjustments) {

    /** A correction of an earlier invoice: positive when the student still owes for that month. */
    public record Adjustment(Invoice of, BigDecimal amount) {
    }

    /** Lessons the student pays for (B). */
    public int chargedCount() {
        return (int) lessons.stream().filter(InvoiceLesson::charged).count();
    }

    public BigDecimal total() {
        return adjustments.stream().map(Adjustment::amount).reduce(tuition.subtract(discountAmount), BigDecimal::add);
    }
}
