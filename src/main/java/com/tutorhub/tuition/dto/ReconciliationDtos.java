package com.tutorhub.tuition.dto;

import com.tutorhub.student.entity.Relationship;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceRow;
import com.tutorhub.tuition.entity.PaymentEventStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All amounts are in VND. */
public final class ReconciliationDtos {

    private ReconciliationDtos() {
    }

    /**
     * Money that arrived in the bank account.
     *
     * @param unmatched the part that is not recorded for an invoice
     * @param invoice the invoice named in the transfer, as it is now; null when there is none
     * @param maybeRecorded the owner recorded a transfer of the same amount for that invoice by hand, so this could be
     *         the same money
     * @param payments what was recorded from this transfer
     */
    public record BankTransaction(UUID id, BigDecimal amount, BigDecimal unmatched, String content, Instant occurredAt,
            PaymentEventStatus status, InvoiceRow invoice, boolean maybeRecorded, List<MatchedPart> payments,
            Instant rejectedAt, String rejectedBy, String rejectReason) {
    }

    public record MatchedPart(UUID paymentId, UUID invoiceId, String invoiceCode, BigDecimal amount) {
    }

    /** {@code counts} covers the whole organization. */
    public record BankTransactionList(Map<PaymentEventStatus, Long> counts, List<BankTransaction> items, int page,
            int size, long total) {
    }

    /** An unpaid invoice this money may belong to. The transfer often comes from a guardian. */
    public record InvoiceChoice(InvoiceRow invoice, List<GuardianName> guardians) {
    }

    public record GuardianName(String fullName, Relationship relationship) {
    }

    /**
     * MATCHED with {@code invoiceId} and {@code amount}, REJECTED with {@code reason}, or PENDING to take a rejection
     * back.
     *
     * @param amount what the caller expects to be recorded: the unmatched part, but at most what the invoice owes;
     *         409 when it changed
     */
    public record ResolveRequest(@NotNull PaymentEventStatus status, UUID invoiceId, BigDecimal amount,
            @Size(max = 300) String reason) {
    }

    /** Transfers that had been missing, and how many of them were matched automatically. */
    public record SyncResult(int received, int matched) {
    }

    /**
     * @param provider SANDBOX is the test gateway; null when nothing is connected
     * @param webhookPath where the gateway sends its notifications
     * @param lastTransferAt when the newest known transfer happened
     */
    public record GatewayStatus(String provider, String webhookPath, Instant connectedAt, Instant lastTransferAt) {
    }

    /** Only the test gateway exists, so there is nothing else to choose. */
    public record UpdateGatewayRequest(@NotNull Boolean connected) {
    }

    public enum Delivery {
        ONCE,
        /** The same notification again, as gateways do when they did not get an answer. */
        TWICE,
        /** The bank has the money, but its notification never arrives. */
        LOST,
        /** Somebody else pretends to be the gateway. */
        WRONG_SIGNATURE
    }

    public record TestTransferRequest(
            @NotNull @Positive @Digits(integer = 9, fraction = 0) BigDecimal amount,
            @NotNull @Size(max = 200) String content, @NotNull Delivery delivery) {
    }

    public enum NotificationResult {
        /** Recorded as a payment of the invoice named in the transfer. */
        MATCHED,
        /** Stored; the owner decides where it belongs. */
        PENDING,
        /** Known already, nothing changed. */
        DUPLICATE,
        /** The signature was wrong, nothing was stored. */
        REFUSED
    }

    /** One result per notification that was sent. */
    public record TestTransferResult(List<NotificationResult> results) {
    }

    public record WebhookResult(NotificationResult result) {
    }
}
