package com.tutorhub.studyclass.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/** What one student pays less. {@code value} is a whole percentage or an amount in VND, and 0 for NONE. */
@Embeddable
public record Discount(
        @Enumerated(EnumType.STRING) @Column(name = "discount_type", nullable = false, length = 20) DiscountType type,
        @Column(name = "discount_value", nullable = false, precision = 12) BigDecimal value) {

    public static final Discount NONE = new Discount(DiscountType.NONE, BigDecimal.ZERO);
}
