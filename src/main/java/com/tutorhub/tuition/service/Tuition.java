package com.tutorhub.tuition.service;

import com.tutorhub.common.validation.VndThousands;
import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.tuition.entity.FeeTerms;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * The formula of docs/design/tuition.md section 1. Plain arithmetic without a database, so the worked examples of the
 * design test it directly.
 */
public final class Tuition {

    private static final int HUNDRED_PERCENT = 100;

    private Tuition() {
    }

    /** What a student pays for one month before corrections of earlier months. */
    public record Charge(BigDecimal tuition, BigDecimal discount) {

        public BigDecimal net() {
            return tuition.subtract(discount);
        }
    }

    /**
     * @param lessons lessons of the class in the month (N)
     * @param charged lessons the student pays for (B)
     */
    public static Charge charge(FeeTerms terms, int lessons, int charged, Discount discount) {
        BigDecimal product = terms.unitPrice().multiply(BigDecimal.valueOf(charged));
        BigDecimal tuition = switch (terms.feeType()) {
            case MONTHLY -> lessons == 0 ? BigDecimal.ZERO : divideToThousands(product, lessons);
            case PER_SESSION -> divideToThousands(product, 1);
        };
        BigDecimal reduction = switch (discount.type()) {
            case NONE -> BigDecimal.ZERO;
            case PERCENT -> divideToThousands(tuition.multiply(discount.value()), HUNDRED_PERCENT);
            case AMOUNT -> discount.value().min(tuition);
        };
        return new Charge(tuition, reduction);
    }

    /** Divides last and rounds once, to the nearest 1,000 VND with 500 going up. */
    private static BigDecimal divideToThousands(BigDecimal amount, int divisor) {
        return amount.divide(VndThousands.THOUSAND.multiply(BigDecimal.valueOf(divisor)), 0, RoundingMode.HALF_UP)
                .multiply(VndThousands.THOUSAND);
    }

    /**
     * How much of each correction fits on an invoice. Amounts owed always fit; amounts given back fit until the
     * invoice reaches zero, and the rest waits for the next one.
     */
    public static List<BigDecimal> fit(BigDecimal net, List<BigDecimal> corrections) {
        BigDecimal[] left = {corrections.stream().filter(c -> c.signum() > 0).reduce(net, BigDecimal::add)};
        return corrections.stream().map(c -> {
            if (c.signum() > 0) {
                return c;
            }
            BigDecimal deduction = c.negate().min(left[0]);
            left[0] = left[0].subtract(deduction);
            return deduction.negate();
        }).toList();
    }
}
