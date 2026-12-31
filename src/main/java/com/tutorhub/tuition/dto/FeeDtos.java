package com.tutorhub.tuition.dto;

import com.tutorhub.common.validation.VndThousands;
import com.tutorhub.tuition.entity.ExcusedAbsenceRule;
import com.tutorhub.tuition.entity.FeePolicy;
import com.tutorhub.tuition.entity.FeeType;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public final class FeeDtos {

    private FeeDtos() {
    }

    /** The price from one month on, until the next policy. {@code unitPrice} is per month or per lesson, in VND. */
    public record FeePolicyResponse(YearMonth from, FeeType feeType, BigDecimal unitPrice,
            ExcusedAbsenceRule excusedAbsenceRule) {

        public static FeePolicyResponse of(FeePolicy p) {
            return new FeePolicyResponse(p.getFrom(), p.getTerms().feeType(), p.getTerms().unitPrice(),
                    p.getTerms().excusedAbsenceRule());
        }
    }

    /**
     * @param current price of this month, or null when none was set yet
     * @param policies newest first, including prices that start later
     * @param openFrom first month without issued invoices after the last one that has some; null when none was issued
     */
    public record ClassFees(FeePolicyResponse current, List<FeePolicyResponse> policies, YearMonth openFrom) {
    }

    /** This month's price of one class, for lists of classes. */
    public record CurrentFee(UUID classId, FeeType feeType, BigDecimal unitPrice) {
    }

    /** {@code from} must be a month without issued invoices. A price that starts in the same month is replaced. */
    public record SetFeeRequest(@NotNull YearMonth from, @NotNull FeeType feeType,
            @NotNull @VndThousands BigDecimal unitPrice, @NotNull ExcusedAbsenceRule excusedAbsenceRule) {
    }
}
