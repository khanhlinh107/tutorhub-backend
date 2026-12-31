package com.tutorhub.tuition.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.schedule.service.LessonPlanChanged;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.tuition.dto.InvoiceDtos.AdjustmentLine;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceDetail;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceList;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceRow;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceState;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceSummary;
import com.tutorhub.tuition.dto.InvoiceDtos.UpdateInvoiceRequest;
import com.tutorhub.tuition.dto.PaymentDtos.PaymentLine;
import com.tutorhub.tuition.dto.PaymentDtos.Transfer;
import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.entity.InvoiceAdjustment;
import com.tutorhub.tuition.entity.InvoiceStatus;
import com.tutorhub.tuition.entity.Payment;
import com.tutorhub.tuition.repository.InvoiceRepository;
import com.tutorhub.tuition.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Issued invoices: who owes what, and cancelling a wrong one. */
@Service
@Transactional(readOnly = true)
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final ClassService classes;
    private final StudentRepository students;
    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final AuditService audit;

    public InvoiceService(InvoiceRepository invoices, PaymentRepository payments, ClassService classes,
            StudentRepository students, OrganizationRepository organizations, UserRepository users,
            AuditService audit) {
        this.invoices = invoices;
        this.payments = payments;
        this.classes = classes;
        this.students = students;
        this.organizations = organizations;
        this.users = users;
        this.audit = audit;
    }

    /**
     * One month, or everything still owed when {@code month} is null. The rows of a month are light, so totals, counts
     * and the page come from the same query and always agree.
     */
    public InvoiceList list(CurrentUser user, YearMonth month, UUID classId, InvoiceState state, String query,
            int page, int size) {
        LocalDate today = BusinessTime.today();
        List<InvoiceRow> owing = invoices.findOwing(user.orgId()).stream().map(b -> InvoiceRow.of(b, today))
                .filter(r -> classId == null || r.classId().equals(classId)).toList();
        List<InvoiceRow> all = month == null ? owing : invoices.findBalances(user.orgId(), month.atDay(1)).stream()
                .map(b -> InvoiceRow.of(b, today)).filter(r -> classId == null || r.classId().equals(classId)).toList();
        List<InvoiceRow> earlier = month == null ? List.of()
                : owing.stream().filter(r -> r.overdue() && r.month().isBefore(month)).toList();

        String text = query == null ? "" : SearchText.normalize(query);
        List<InvoiceRow> matching = all.stream().filter(r -> SearchText
                .of(r.code(), r.studentCode(), r.studentName()).contains(text)).toList();
        Map<InvoiceState, Long> counts = new EnumMap<>(InvoiceState.class);
        for (InvoiceState s : InvoiceState.values()) {
            counts.put(s, matching.stream().filter(r -> r.state() == s).count());
        }
        List<InvoiceRow> chosen = matching.stream().filter(r -> state == null || r.state() == state).toList();
        PageRequest slice = PageResponse.request(page, size, Sort.unsorted());
        return new InvoiceList(summary(all, earlier), counts,
                chosen.stream().skip(slice.getOffset()).limit(slice.getPageSize()).toList(), slice.getPageNumber(),
                slice.getPageSize(), chosen.size());
    }

    private static InvoiceSummary summary(List<InvoiceRow> all, List<InvoiceRow> earlier) {
        List<InvoiceRow> issued = all.stream()
                .filter(r -> r.state() != InvoiceState.DRAFT && r.state() != InvoiceState.CANCELLED).toList();
        return new InvoiceSummary(issued.size(), sum(issued, InvoiceRow::total), sum(issued, InvoiceRow::paid),
                sum(issued, InvoiceRow::remaining),
                (int) issued.stream().filter(r -> r.state() != InvoiceState.PAID).count(),
                earlier.size(), sum(earlier, InvoiceRow::remaining));
    }

    private static BigDecimal sum(List<InvoiceRow> rows, Function<InvoiceRow, BigDecimal> amount) {
        return rows.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Every invoice of a student in all classes, newest first. */
    public List<InvoiceRow> ofStudent(CurrentUser user, UUID studentId) {
        if (!students.existsByIdAndOrgId(studentId, user.orgId())) {
            throw new NotFoundException("Student not found");
        }
        LocalDate today = BusinessTime.today();
        return invoices.findBalancesOfStudent(user.orgId(), studentId).stream().map(b -> InvoiceRow.of(b, today))
                .toList();
    }

    public InvoiceDetail get(CurrentUser user, UUID id) {
        return describe(invoices.findByIdAndOrgId(id, user.orgId()).orElseThrow(InvoiceService::notFound));
    }

    @Transactional
    public InvoiceDetail update(CurrentUser user, UUID id, UpdateInvoiceRequest request) {
        boolean cancel = request.status() == InvoiceStatus.CANCELLED;
        if (cancel == (request.dueDate() != null) || !cancel && request.status() != null) {
            throw ApiException.badRequest("INVALID_INVOICE_CHANGE", "Send either dueDate or status CANCELLED");
        }
        // The class first, like the batch, so a correction of this invoice cannot be issued meanwhile
        classes.lockVisible(user, invoices.findClassId(id, user.orgId()).orElseThrow(InvoiceService::notFound));
        Invoice invoice = invoices.findForUpdateByIdAndOrgId(id, user.orgId()).orElseThrow(InvoiceService::notFound);
        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            throw ApiException.conflict("INVOICE_NOT_ISSUED", "Only an issued invoice can be changed");
        }
        Map<String, ?> before = snapshot(invoice);
        if (cancel) {
            cancel(user, invoice, request.reason());
        } else {
            InvoiceBatchService.requireDueDate(request.dueDate());
            invoice.setDueDate(request.dueDate());
        }
        audit.record(user, user.orgId(), cancel ? "INVOICE_CANCELLED" : "INVOICE_DUE_DATE_CHANGED", "invoice", id,
                before, snapshot(invoice));
        return describe(invoice);
    }

    private void cancel(CurrentUser user, Invoice invoice, String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "Give a reason for cancelling the invoice");
        }
        if (payments.sumConfirmed(user.orgId(), invoice.getId()).signum() > 0) {
            throw ApiException.conflict("INVOICE_HAS_PAYMENTS", "Cancel the payments of this invoice first");
        }
        List<InvoiceAdjustment> later = invoices.findAdjustmentsOf(user.orgId(), invoice.getId());
        if (!later.isEmpty()) {
            throw ApiException.conflict("INVOICE_ADJUSTED_LATER", "A later invoice already corrects this one",
                    later.stream().map(a -> line(a.getInvoice(), a.getAmount())).toList());
        }
        invoice.cancel(user.userId(), Instant.now(), reason.strip());
    }

    /**
     * The number of lessons decides the price of each one, so lessons can neither be added to nor removed from a month
     * whose invoices were issued. Attendance and make-up lessons still can change; that becomes a correction.
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireOpenMonths(LessonPlanChanged event) {
        StudyClass studyClass = event.studyClass();
        event.days().stream().map(YearMonth::from).distinct().forEach(month -> {
            if (invoices.existsIssued(studyClass.getOrgId(), studyClass.getId(), month.atDay(1), month.atDay(1))) {
                throw ApiException.conflict("PERIOD_ALREADY_ISSUED",
                        "Tuition of this month was already issued, so its lessons can no longer be added or removed");
            }
        });
    }

    private InvoiceDetail describe(Invoice i) {
        BigDecimal paid = payments.sumConfirmed(i.getOrgId(), i.getId());
        InvoiceState state = InvoiceState.of(i.getStatus(), i.getTotalAmount(), paid);
        boolean owed = state == InvoiceState.UNPAID || state == InvoiceState.PARTIAL;
        BigDecimal remaining = owed ? i.getTotalAmount().subtract(paid) : BigDecimal.ZERO;
        List<Payment> received = payments.findByOrgIdAndInvoiceIdOrderByCreatedAt(i.getOrgId(), i.getId());
        Map<UUID, String> names = users.findAllById(Stream.concat(Stream.of(i.getIssuedBy(), i.getCancelledBy()),
                received.stream().map(Payment::getRecordedBy)).filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
        return new InvoiceDetail(i.getId(), i.getCode(), i.getMonth(), i.getStudyClass().getId(),
                i.getStudyClass().getName(), i.getStudyClass().getSubject(), i.getEnrollment().getStudent().getId(),
                i.getEnrollment().getStudent().getCode(), i.getEnrollment().getStudent().getFullName(), i.getTerms(),
                i.getLessonCount(), i.getChargedCount(), i.getLessons(), i.getTuitionAmount(), i.getDiscount(),
                i.getDiscountAmount(),
                i.getAdjustments().stream().map(a -> line(a.getAdjusted(), a.getAmount())).toList(),
                invoices.findAdjustmentsOf(i.getOrgId(), i.getId()).stream()
                        .map(a -> line(a.getInvoice(), a.getAmount())).toList(),
                i.getTotalAmount(), paid, remaining, i.getDueDate(), state,
                owed && i.getDueDate().isBefore(BusinessTime.today()), i.getIssuedAt(), names.get(i.getIssuedBy()),
                i.getCancelledAt(), names.get(i.getCancelledBy()), i.getCancelReason(),
                received.stream().map(p -> new PaymentLine(p.getId(), p.getReceiptNo(), p.getMethod(), p.getAmount(),
                        p.getPaidOn(), p.getNote(), p.getStatus(), p.getCreatedAt(), names.get(p.getRecordedBy()),
                        p.getEvent() != null, p.getCancelReason())).toList(),
                owed ? transfer(i, remaining) : null);
    }

    private Transfer transfer(Invoice i, BigDecimal remaining) {
        Organization o = organizations.findById(i.getOrgId()).orElseThrow();
        return o.getBankBin() == null ? null
                : new Transfer(VietQr.of(o.getBankBin(), o.getBankAccountNo(), remaining, i.getCode()), o.getBankBin(),
                        o.getBankAccountNo(), o.getBankAccountName(), remaining, i.getCode());
    }

    private static AdjustmentLine line(Invoice other, BigDecimal amount) {
        return new AdjustmentLine(other.getId(), other.getCode(), other.getMonth(), amount);
    }

    private static Map<String, ?> snapshot(Invoice i) {
        return Map.of("code", i.getCode(), "studentName", i.getEnrollment().getStudent().getFullName(),
                "total", i.getTotalAmount(), "dueDate", i.getDueDate().toString(), "status", i.getStatus(),
                "reason", Objects.requireNonNullElse(i.getCancelReason(), ""));
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Invoice not found");
    }
}
