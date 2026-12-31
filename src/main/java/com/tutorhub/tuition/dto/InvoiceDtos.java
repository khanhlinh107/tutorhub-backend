package com.tutorhub.tuition.dto;

import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.tuition.dto.PaymentDtos.PaymentLine;
import com.tutorhub.tuition.dto.PaymentDtos.Transfer;
import com.tutorhub.tuition.entity.FeeTerms;
import com.tutorhub.tuition.entity.InvoiceLesson;
import com.tutorhub.tuition.entity.InvoiceStatus;
import com.tutorhub.tuition.repository.InvoiceRepository.Balance;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** All amounts are in VND. */
public final class InvoiceDtos {

    private InvoiceDtos() {
    }

    public record BatchPreview(YearMonth month, List<ClassPreview> classes) {
    }

    public enum BatchState {
        READY,
        /** The class has no price for the month. */
        NO_FEE,
        /** Lessons in {@code missing} still need attendance. */
        ATTENDANCE_MISSING,
        /** Everybody has an issued invoice, or no lesson or student was in the month. */
        NOTHING_TO_ISSUE
    }

    /**
     * @param fee the price for the month, or null
     * @param lessons lessons planned for the month, including cancelled ones
     * @param issued students with an issued invoice
     * @param drafts students with a draft; issuing calculates it again
     * @param toIssue students who still need an issued invoice
     * @param total sum of the invoices to issue; null when it cannot be calculated yet
     */
    public record ClassPreview(UUID classId, String className, String subject, FeeTerms fee, int lessons, int issued,
            int drafts, int toIssue, BigDecimal total, BatchState state, List<MissingLesson> missing) {
    }

    /**
     * A lesson that ended without attendance for some students. It may belong to an earlier month that was issued.
     *
     * @param originalDate the day it was planned for, or the day of the lesson it makes up
     */
    public record MissingLesson(UUID sessionId, LocalDate date, LocalDate originalDate, boolean makeup,
            int students) {
    }

    public record ClassInvoicePreview(ClassPreview summary, List<StudentPreview> students) {
    }

    /** {@code lessons} explains the amount: {@code chargedCount} of {@code summary.lessons} are charged. */
    public record StudentPreview(UUID enrollmentId, UUID studentId, String studentCode, String studentName,
            List<InvoiceLesson> lessons, int chargedCount, BigDecimal tuition, Discount discount,
            BigDecimal discountAmount, List<AdjustmentLine> adjustments, BigDecimal total) {
    }

    /** A correction of an earlier month. {@code invoiceId} is the other invoice. */
    public record AdjustmentLine(UUID invoiceId, String code, YearMonth month, BigDecimal amount) {
    }

    /**
     * Issues, or only drafts, the invoices of these classes. Students who already have an issued invoice are skipped,
     * so sending the same request twice creates nothing twice.
     *
     * @param expectedTotal the total the caller saw; 409 when attendance or prices changed since then
     */
    public record BatchRequest(@NotNull YearMonth month, @NotEmpty @Size(max = 500) Set<@NotNull UUID> classIds,
            @NotNull LocalDate dueDate, boolean publish, @NotNull BigDecimal expectedTotal) {
    }

    public record BatchResult(YearMonth month, boolean published, int invoices, BigDecimal total) {
    }

    /** DRAFT and CANCELLED are not owed. The others follow from the confirmed payments. */
    public enum InvoiceState {
        DRAFT,
        UNPAID,
        PARTIAL,
        PAID,
        CANCELLED;

        public static InvoiceState of(InvoiceStatus status, BigDecimal total, BigDecimal paid) {
            return switch (status) {
                case DRAFT -> DRAFT;
                case CANCELLED -> CANCELLED;
                case ISSUED -> paid.compareTo(total) >= 0 ? PAID : paid.signum() == 0 ? UNPAID : PARTIAL;
            };
        }
    }

    public record InvoiceRow(UUID id, String code, YearMonth month, UUID classId, String className, String subject,
            UUID enrollmentId, UUID studentId, String studentCode, String studentName, LocalDate dueDate,
            BigDecimal total, BigDecimal paid, BigDecimal remaining, InvoiceState state, boolean overdue) {

        public static InvoiceRow of(Balance b, LocalDate today) {
            InvoiceState state = InvoiceState.of(b.getStatus(), b.getTotal(), b.getPaid());
            boolean owed = state == InvoiceState.UNPAID || state == InvoiceState.PARTIAL;
            return new InvoiceRow(b.getId(), b.getCode(), YearMonth.from(b.getPeriod()), b.getClassId(),
                    b.getClassName(), b.getSubject(), b.getEnrollmentId(), b.getStudentId(), b.getStudentCode(),
                    b.getStudentName(), b.getDueDate(), b.getTotal(), b.getPaid(),
                    owed ? b.getTotal().subtract(b.getPaid()) : BigDecimal.ZERO, state,
                    owed && b.getDueDate().isBefore(today));
        }
    }

    /** {@code counts} has the number of invoices per state, for the current class and search text. */
    public record InvoiceList(InvoiceSummary summary, Map<InvoiceState, Long> counts, List<InvoiceRow> items, int page,
            int size, long total) {
    }

    /**
     * Totals of issued invoices of the chosen month and class.
     *
     * @param owing issued invoices that are not fully paid
     * @param earlierOverdue overdue invoices of earlier months
     */
    public record InvoiceSummary(int issued, BigDecimal issuedAmount, BigDecimal paidAmount,
            BigDecimal remainingAmount, int owing, int earlierOverdue, BigDecimal earlierOverdueAmount) {
    }

    /**
     * @param adjustments corrections of earlier months that are part of {@code total}
     * @param adjustedLater corrections of this invoice in later ones
     * @param payments oldest first, including cancelled ones
     * @param transfer how to pay the rest from a bank app; null when nothing is owed or the organization has no bank
     *         account yet
     */
    public record InvoiceDetail(UUID id, String code, YearMonth month, UUID classId, String className, String subject,
            UUID studentId, String studentCode, String studentName, FeeTerms fee, int lessonCount, int chargedCount,
            List<InvoiceLesson> lessons, BigDecimal tuition, Discount discount, BigDecimal discountAmount,
            List<AdjustmentLine> adjustments, List<AdjustmentLine> adjustedLater, BigDecimal total, BigDecimal paid,
            BigDecimal remaining, LocalDate dueDate, InvoiceState state, boolean overdue, Instant issuedAt,
            String issuedBy, Instant cancelledAt, String cancelledBy, String cancelReason, List<PaymentLine> payments,
            Transfer transfer) {
    }

    /** Either a new due date, or status CANCELLED with a reason. Amounts of an issued invoice never change. */
    public record UpdateInvoiceRequest(LocalDate dueDate, InvoiceStatus status, @Size(max = 300) String reason) {
    }
}
