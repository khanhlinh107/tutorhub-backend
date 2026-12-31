package com.tutorhub.tuition.dto;

import com.tutorhub.tuition.entity.PaymentMethod;
import com.tutorhub.tuition.entity.PaymentStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/** All amounts are in VND. */
public final class PaymentDtos {

    private PaymentDtos() {
    }

    /** Money received for an invoice. {@code cancelReason} is set when it was recorded by mistake. */
    public record PaymentLine(UUID id, String receiptNo, PaymentMethod method, BigDecimal amount, LocalDate paidOn,
            String note, PaymentStatus status, Instant recordedAt, String recordedBy, String cancelReason) {
    }

    /** What a bank app needs to pay the rest of an invoice. {@code qr} is the text inside the VietQR code. */
    public record Transfer(String qr, String bankBin, String accountNo, String accountName, BigDecimal amount,
            String content) {
    }

    /**
     * @param paidOn the day the money was received; from the first day of the invoiced month until today
     * @param expectedRemaining what the caller saw as owed; 409 when it changed, so the same money is not recorded
     *         twice
     */
    public record RecordPaymentRequest(@NotNull PaymentMethod method,
            @NotNull @Positive @Digits(integer = 9, fraction = 0) BigDecimal amount, @NotNull LocalDate paidOn,
            @Size(max = 300) String note, @NotNull BigDecimal expectedRemaining) {
    }

    /** {@code status} must be CANCELLED: payments are never changed in another way. */
    public record CancelPaymentRequest(@NotNull PaymentStatus status, @NotBlank @Size(max = 300) String reason) {
    }

    /** {@code remainingAfter} is what was owed right after this payment, so a reprint shows the same number. */
    public record Receipt(UUID id, String receiptNo, PaymentStatus status, String organizationName, UUID invoiceId,
            String invoiceCode, YearMonth month, String className, String studentCode, String studentName,
            PaymentMethod method, BigDecimal amount, BigDecimal remainingAfter, LocalDate paidOn, String note,
            Instant recordedAt, String recordedBy, Instant cancelledAt, String cancelReason) {
    }
}
