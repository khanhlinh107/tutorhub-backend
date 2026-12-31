package com.tutorhub.tuition.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

/** How a class charges. An invoice keeps its own copy, so a new price never changes an issued invoice. */
@Embeddable
public record FeeTerms(
        @Enumerated(EnumType.STRING) @Column(name = "fee_type", nullable = false, length = 20) FeeType feeType,
        @Column(name = "unit_price", nullable = false, precision = 12) BigDecimal unitPrice,
        @Enumerated(EnumType.STRING) @Column(name = "excused_absence_rule", nullable = false, length = 20)
        ExcusedAbsenceRule excusedAbsenceRule) {
}
