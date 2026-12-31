package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tuition of one enrollment for one month. The amounts and what they were calculated from never change: a mistake is
 * fixed by cancelling the invoice, and a later correction goes into the invoice of a following month.
 */
@Entity
@Table(name = "invoices")
public class Invoice extends BaseEntity {

    /** Length of the letters and the month in front of the running number, for example HP0127 in HP01270002. */
    public static final int CODE_PREFIX_LENGTH = 6;

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false, updatable = false)
    private Enrollment enrollment;

    @Column(name = "code", nullable = false, updatable = false, length = 20)
    private String code;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Embedded
    @AttributeOverride(name = "feeType", column = @Column(name = "fee_type", nullable = false, updatable = false,
            length = 20))
    @AttributeOverride(name = "unitPrice", column = @Column(name = "unit_price", nullable = false, updatable = false,
            precision = 12))
    @AttributeOverride(name = "excusedAbsenceRule", column = @Column(name = "excused_absence_rule", nullable = false,
            updatable = false, length = 20))
    private FeeTerms terms;

    @Column(name = "lesson_count", nullable = false, updatable = false)
    private int lessonCount;

    @Column(name = "charged_count", nullable = false, updatable = false)
    private int chargedCount;

    @Convert(converter = InvoiceLessonsConverter.class)
    @Column(name = "lessons", nullable = false, updatable = false, length = 20000)
    private List<InvoiceLesson> lessons;

    @Embedded
    @AttributeOverride(name = "type", column = @Column(name = "discount_type", nullable = false, updatable = false,
            length = 20))
    @AttributeOverride(name = "value", column = @Column(name = "discount_value", nullable = false, updatable = false,
            precision = 12))
    private Discount discount;

    @Column(name = "tuition_amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal tuitionAmount;

    @Column(name = "discount_amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal discountAmount;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InvoiceAdjustment> adjustments = new ArrayList<>();

    @Column(name = "total_amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvoiceStatus status;

    @Column(name = "live_marker")
    private Boolean liveMarker;

    @Column(name = "issued_at")
    private Instant issuedAt;

    @Column(name = "issued_by")
    private UUID issuedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    protected Invoice() {
    }

    /** A draft. Drafts are replaced by a fresh calculation, never changed. */
    public Invoice(Enrollment enrollment, YearMonth month, String code, LocalDate dueDate, Calculation calculation) {
        this.orgId = enrollment.getStudyClass().getOrgId();
        this.enrollment = enrollment;
        this.code = code;
        this.periodStart = month.atDay(1);
        this.dueDate = dueDate;
        this.terms = calculation.terms();
        this.lessonCount = calculation.lessonCount();
        this.chargedCount = calculation.chargedCount();
        this.lessons = calculation.lessons();
        this.discount = calculation.discount();
        this.tuitionAmount = calculation.tuition();
        this.discountAmount = calculation.discountAmount();
        calculation.adjustments().forEach(a -> adjustments.add(new InvoiceAdjustment(this, a.of(), a.amount())));
        this.totalAmount = calculation.total();
        this.status = InvoiceStatus.DRAFT;
        this.liveMarker = Boolean.TRUE;
    }

    public void issue(UUID userId, Instant now) {
        status = InvoiceStatus.ISSUED;
        issuedAt = now;
        issuedBy = userId;
    }

    public void cancel(UUID userId, Instant now, String reason) {
        status = InvoiceStatus.CANCELLED;
        liveMarker = null;
        cancelledAt = now;
        cancelledBy = userId;
        cancelReason = reason;
    }

    /** What the invoice charged for its own month, without corrections of earlier months. */
    public BigDecimal ownAmount() {
        return tuitionAmount.subtract(discountAmount);
    }

    public UUID getOrgId() {
        return orgId;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public StudyClass getStudyClass() {
        return enrollment.getStudyClass();
    }

    public String getCode() {
        return code;
    }

    public YearMonth getMonth() {
        return YearMonth.from(periodStart);
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public FeeTerms getTerms() {
        return terms;
    }

    public int getLessonCount() {
        return lessonCount;
    }

    public int getChargedCount() {
        return chargedCount;
    }

    public List<InvoiceLesson> getLessons() {
        return lessons;
    }

    public Discount getDiscount() {
        return discount;
    }

    public BigDecimal getTuitionAmount() {
        return tuitionAmount;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public List<InvoiceAdjustment> getAdjustments() {
        return adjustments;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public UUID getIssuedBy() {
        return issuedBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public UUID getCancelledBy() {
        return cancelledBy;
    }

    public String getCancelReason() {
        return cancelReason;
    }
}
