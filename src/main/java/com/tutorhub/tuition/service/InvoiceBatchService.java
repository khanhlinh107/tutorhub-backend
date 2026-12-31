package com.tutorhub.tuition.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.tuition.dto.InvoiceDtos.AdjustmentLine;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchPreview;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchRequest;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchResult;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchState;
import com.tutorhub.tuition.dto.InvoiceDtos.ClassInvoicePreview;
import com.tutorhub.tuition.dto.InvoiceDtos.ClassPreview;
import com.tutorhub.tuition.dto.InvoiceDtos.StudentPreview;
import com.tutorhub.tuition.entity.Calculation;
import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.repository.InvoiceRepository;
import com.tutorhub.tuition.service.Billing.Bill;
import com.tutorhub.tuition.service.Billing.ClassBills;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The invoices of one month for many classes at once: a preview, and drafting or issuing them. */
@Service
@Transactional(readOnly = true)
public class InvoiceBatchService {

    static final int MAX_DUE_YEARS = 1;

    private final Billing billing;
    private final InvoiceRepository invoices;
    private final StudyClassRepository classes;
    private final ClassService classService;
    private final OrganizationRepository organizations;
    private final AuditService audit;

    public InvoiceBatchService(Billing billing, InvoiceRepository invoices, StudyClassRepository classes,
            ClassService classService, OrganizationRepository organizations, AuditService audit) {
        this.billing = billing;
        this.invoices = invoices;
        this.classes = classes;
        this.classService = classService;
        this.organizations = organizations;
        this.audit = audit;
    }

    /** Open classes, and closed or draft ones that still have something to invoice. */
    public BatchPreview preview(CurrentUser user, YearMonth month) {
        requireFinished(month);
        return new BatchPreview(month, billing.prepare(user.orgId(), month,
                        classes.findByOrgIdOrderByName(user.orgId())).stream()
                .filter(c -> c.studyClass().getStatus() == ClassStatus.ACTIVE || c.toIssue() > 0 || c.issued() > 0)
                .map(InvoiceBatchService::describe).toList());
    }

    public ClassInvoicePreview preview(CurrentUser user, UUID classId, YearMonth month) {
        StudyClass studyClass = classService.requireVisible(user, classId);
        requireFinished(month);
        ClassBills bills = billing.prepare(user.orgId(), month, List.of(studyClass)).getFirst();
        return new ClassInvoicePreview(describe(bills),
                bills.bills().stream().map(InvoiceBatchService::describe).toList());
    }

    /**
     * Locks the organization, because invoice numbers count up, and every class, so attendance and prices stay as they
     * are until the invoices are saved.
     */
    @Transactional
    public BatchResult save(CurrentUser user, BatchRequest request) {
        YearMonth month = request.month();
        requireFinished(month);
        requireDueDate(request.dueDate());
        organizations.findForUpdateById(user.orgId()).orElseThrow();
        List<StudyClass> locked = new ArrayList<>();
        request.classIds().stream().sorted().forEach(id -> locked.add(classes
                .findForUpdateByIdAndOrgId(id, user.orgId())
                .orElseThrow(() -> new NotFoundException("Class not found"))));
        locked.sort(Comparator.comparing(StudyClass::getName).thenComparing(StudyClass::getId));

        List<ClassBills> prepared = billing.prepare(user.orgId(), month, locked);
        List<ClassPreview> notReady = prepared.stream().map(InvoiceBatchService::describe)
                .filter(c -> c.state() == BatchState.NO_FEE || c.state() == BatchState.ATTENDANCE_MISSING).toList();
        if (!notReady.isEmpty()) {
            throw ApiException.conflict("BATCH_NOT_READY", "A class has no price or needs attendance first", notReady);
        }
        int count = prepared.stream().mapToInt(c -> c.bills().size()).sum();
        BigDecimal total = prepared.stream().map(ClassBills::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Nothing left means that the same request already succeeded, for example after a lost connection
        if (count > 0 && total.compareTo(request.expectedTotal()) != 0) {
            throw ApiException.conflict("INVOICES_CHANGED", "The amounts changed; check them again");
        }
        create(user, request, prepared);
        return new BatchResult(month, request.publish(), count, total);
    }

    private void create(CurrentUser user, BatchRequest request, List<ClassBills> prepared) {
        UUID orgId = user.orgId();
        YearMonth month = request.month();
        List<UUID> classIds = prepared.stream().map(c -> c.studyClass().getId()).toList();
        // Every call calculates again, so an outdated draft is never issued
        invoices.deleteDraftAdjustments(orgId, classIds, month.atDay(1));
        invoices.deleteDrafts(orgId, classIds, month.atDay(1));

        int number = invoices.findLastNumber(orgId, month.atDay(1));
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        for (ClassBills c : prepared) {
            for (Bill bill : c.bills()) {
                Invoice invoice = new Invoice(bill.enrollment(), month, code(month, ++number), request.dueDate(),
                        bill.calculation());
                if (request.publish()) {
                    invoice.issue(user.userId(), now);
                }
                invoices.save(invoice);
            }
            if (request.publish() && !c.bills().isEmpty()) {
                audit.record(user, orgId, "INVOICES_ISSUED", "class", c.studyClass().getId(), null,
                        Map.of("className", c.studyClass().getName(), "month", month.toString(), "invoices",
                                c.bills().size(), "total", c.total(), "dueDate", request.dueDate().toString()));
            }
        }
    }

    private static String code(YearMonth month, int number) {
        return "HP%02d%02d%04d".formatted(month.getMonthValue(), month.getYear() % 100, number);
    }

    /** Tuition depends on what happened in the month, so it is calculated when the month is over. */
    private static void requireFinished(YearMonth month) {
        if (!month.atEndOfMonth().isBefore(BusinessTime.today())) {
            throw ApiException.conflict("PERIOD_NOT_FINISHED", "Invoices are issued after the end of the month");
        }
    }

    static void requireDueDate(LocalDate dueDate) {
        LocalDate today = BusinessTime.today();
        if (dueDate.isBefore(today) || dueDate.isAfter(today.plusYears(MAX_DUE_YEARS))) {
            throw ApiException.badRequest("INVALID_DUE_DATE", "The due date must be within a year from today");
        }
    }

    private static ClassPreview describe(ClassBills c) {
        BatchState state = c.toIssue() == 0 ? BatchState.NOTHING_TO_ISSUE
                : c.terms() == null ? BatchState.NO_FEE
                : c.missing().isEmpty() ? BatchState.READY : BatchState.ATTENDANCE_MISSING;
        return new ClassPreview(c.studyClass().getId(), c.studyClass().getName(), c.studyClass().getSubject(),
                c.terms(), c.lessons(), c.issued(), c.drafts(), c.toIssue(),
                state == BatchState.READY ? c.total() : null, state, c.missing());
    }

    private static StudentPreview describe(Bill bill) {
        Calculation calculation = bill.calculation();
        return new StudentPreview(bill.enrollment().getId(), bill.enrollment().getStudent().getId(),
                bill.enrollment().getStudent().getCode(), bill.enrollment().getStudent().getFullName(),
                calculation.lessons(), calculation.chargedCount(), calculation.tuition(), calculation.discount(),
                calculation.discountAmount(), calculation.adjustments().stream().map(a -> new AdjustmentLine(
                        a.of().getId(), a.of().getCode(), a.of().getMonth(), a.amount())).toList(),
                calculation.total());
    }
}
