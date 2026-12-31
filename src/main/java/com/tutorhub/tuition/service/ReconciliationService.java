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
import com.tutorhub.integration.entity.Integration;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.student.entity.StudentGuardian;
import com.tutorhub.student.repository.StudentGuardianRepository;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceRow;
import com.tutorhub.tuition.dto.ReconciliationDtos.BankTransaction;
import com.tutorhub.tuition.dto.ReconciliationDtos.BankTransactionList;
import com.tutorhub.tuition.dto.ReconciliationDtos.GuardianName;
import com.tutorhub.tuition.dto.ReconciliationDtos.InvoiceChoice;
import com.tutorhub.tuition.dto.ReconciliationDtos.MatchedPart;
import com.tutorhub.tuition.dto.ReconciliationDtos.NotificationResult;
import com.tutorhub.tuition.dto.ReconciliationDtos.ResolveRequest;
import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.entity.InvoiceStatus;
import com.tutorhub.tuition.entity.Payment;
import com.tutorhub.tuition.entity.PaymentEvent;
import com.tutorhub.tuition.entity.PaymentEventStatus;
import com.tutorhub.tuition.entity.PaymentMethod;
import com.tutorhub.tuition.repository.InvoiceRepository;
import com.tutorhub.tuition.repository.PaymentEventRepository;
import com.tutorhub.tuition.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds the invoice for money that arrived in the bank account. Only a transfer that names one invoice and pays
 * exactly what it still owes is recorded without asking; everything else waits for the owner.
 */
@Service
@Transactional(readOnly = true)
public class ReconciliationService {

    private static final int MAX_CHOICES = 20;

    private final PaymentEventRepository events;
    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final PaymentService paymentService;
    private final OrganizationRepository organizations;
    private final StudentGuardianRepository guardians;
    private final UserRepository users;
    private final AuditService audit;

    public ReconciliationService(PaymentEventRepository events, PaymentRepository payments, InvoiceRepository invoices,
            PaymentService paymentService, OrganizationRepository organizations, StudentGuardianRepository guardians,
            UserRepository users, AuditService audit) {
        this.events = events;
        this.payments = payments;
        this.invoices = invoices;
        this.paymentService = paymentService;
        this.organizations = organizations;
        this.guardians = guardians;
        this.users = users;
        this.audit = audit;
    }

    /** Locks the organization, so the same transfer reported twice at the same moment is stored once. */
    @Transactional
    public NotificationResult receive(Integration connection, BankTransfer transfer) {
        UUID orgId = connection.getOrgId();
        organizations.findForUpdateById(orgId).orElseThrow();
        if (events.existsByOrgIdAndProviderAndProviderEventId(orgId, connection.getProvider(), transfer.id())) {
            return NotificationResult.DUPLICATE;
        }
        Set<String> codes = InvoiceCode.findIn(transfer.content());
        Invoice invoice = codes.size() != 1 ? null
                : invoices.findForUpdateByOrgIdAndCode(orgId, codes.iterator().next())
                        .filter(i -> i.getStatus() != InvoiceStatus.DRAFT).orElse(null);
        PaymentEvent event = events.save(new PaymentEvent(orgId, connection.getProvider(), transfer.id(),
                transfer.amount(), transfer.content(), transfer.occurredAt(), invoice == null ? null : invoice.getId()));
        if (invoice == null || invoice.getStatus() != InvoiceStatus.ISSUED
                || paymentService.remaining(invoice).compareTo(event.getAmount()) != 0
                || recordedByHand(payments.findConfirmed(orgId, Set.of(invoice.getId())), event)) {
            return NotificationResult.PENDING;
        }
        pay(null, event, invoice, event.getAmount());
        event.match();
        return NotificationResult.MATCHED;
    }

    /** Pending transfers with the oldest first, rejected and matched ones with the newest first. */
    public BankTransactionList list(CurrentUser user, PaymentEventStatus status, int page, int size) {
        Map<PaymentEventStatus, Long> counts = new EnumMap<>(PaymentEventStatus.class);
        for (PaymentEventStatus s : PaymentEventStatus.values()) {
            counts.put(s, events.countByOrgIdAndStatus(user.orgId(), s));
        }
        Sort sort = Sort.by(status == PaymentEventStatus.PENDING ? Sort.Direction.ASC : Sort.Direction.DESC,
                "occurredAt", "createdAt");
        Page<PaymentEvent> found = events.findByOrgIdAndStatus(user.orgId(), status,
                PageResponse.request(page, size, sort));
        return new BankTransactionList(counts, describe(user.orgId(), found.getContent()), found.getNumber(),
                found.getSize(), found.getTotalElements());
    }

    /**
     * Unpaid invoices this money may belong to: without a search text those that owe exactly this amount, otherwise
     * those with this code, student or guardian.
     */
    public List<InvoiceChoice> choices(CurrentUser user, UUID id, String query) {
        PaymentEvent event = events.findByIdAndOrgId(id, user.orgId()).orElseThrow(ReconciliationService::notFound);
        BigDecimal unmatched = event.getAmount().subtract(payments.sumOfEvent(user.orgId(), id));
        LocalDate today = BusinessTime.today();
        List<InvoiceRow> owing = invoices.findOwing(user.orgId()).stream().map(b -> InvoiceRow.of(b, today)).toList();
        Map<UUID, List<StudentGuardian>> families = guardians.findByOrgIdAndStudentIdInAndActiveMarkerTrue(user.orgId(),
                owing.stream().map(InvoiceRow::studentId).collect(Collectors.toSet())).stream()
                .collect(Collectors.groupingBy(link -> link.getStudent().getId()));
        String text = query == null ? "" : SearchText.normalize(query);
        return owing.stream()
                .map(row -> new InvoiceChoice(row, families.getOrDefault(row.studentId(), List.of()).stream()
                        .map(link -> new GuardianName(link.getGuardian().getFullName(), link.getRelationship()))
                        .toList()))
                .filter(choice -> text.isEmpty() ? choice.invoice().remaining().compareTo(unmatched) == 0
                        : matches(choice, text))
                .limit(MAX_CHOICES).toList();
    }

    private static boolean matches(InvoiceChoice choice, String text) {
        InvoiceRow row = choice.invoice();
        return SearchText.of(row.code(), row.studentCode(), row.studentName(), choice.guardians().stream()
                .map(GuardianName::fullName).collect(Collectors.joining(" "))).contains(text);
    }

    /** Records the transfer for an invoice, rejects what is left of it, or takes a rejection back. */
    @Transactional
    public BankTransaction resolve(CurrentUser user, UUID id, ResolveRequest request) {
        organizations.findForUpdateById(user.orgId()).orElseThrow();
        PaymentEvent event = events.findByIdAndOrgId(id, user.orgId()).orElseThrow(ReconciliationService::notFound);
        boolean undo = request.status() == PaymentEventStatus.PENDING;
        if (event.getStatus() != (undo ? PaymentEventStatus.REJECTED : PaymentEventStatus.PENDING)) {
            throw ApiException.conflict("TRANSFER_ALREADY_HANDLED", "The transfer was already handled");
        }
        Map<String, ?> before = snapshot(event);
        switch (request.status()) {
            case MATCHED -> match(user, event, request);
            case REJECTED -> {
                if (request.reason() == null || request.reason().isBlank()) {
                    throw ApiException.badRequest("REASON_REQUIRED", "Give a reason for rejecting the transfer");
                }
                event.reject(user.userId(), Instant.now(), request.reason().strip());
                audit.record(user, user.orgId(), "TRANSFER_REJECTED", "payment_event", id, before, snapshot(event));
            }
            case PENDING -> {
                event.reopen();
                audit.record(user, user.orgId(), "TRANSFER_REOPENED", "payment_event", id, before, snapshot(event));
            }
        }
        return describe(user.orgId(), List.of(event)).getFirst();
    }

    private void match(CurrentUser user, PaymentEvent event, ResolveRequest request) {
        if (request.invoiceId() == null || request.amount() == null) {
            throw ApiException.badRequest("INVOICE_REQUIRED", "Choose an invoice and the amount to record for it");
        }
        Invoice invoice = invoices.findForUpdateByIdAndOrgId(request.invoiceId(), user.orgId())
                .orElseThrow(() -> new NotFoundException("Invoice not found"));
        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            throw ApiException.conflict("INVOICE_NOT_ISSUED", "Only an issued invoice can be paid");
        }
        BigDecimal unmatched = event.getAmount().subtract(payments.sumOfEvent(user.orgId(), event.getId()));
        BigDecimal amount = unmatched.min(paymentService.remaining(invoice));
        if (amount.signum() == 0 || amount.compareTo(request.amount()) != 0) {
            throw ApiException.conflict("REMAINING_CHANGED", "The amount owed changed; check whether it was recorded");
        }
        pay(user, event, invoice, amount);
        if (amount.compareTo(unmatched) == 0) {
            event.match();
        }
    }

    private void pay(CurrentUser user, PaymentEvent event, Invoice invoice, BigDecimal amount) {
        paymentService.confirm(user, invoice, amount, PaymentMethod.TRANSFER, BusinessTime.dateOf(event.getOccurredAt()),
                null, event);
    }

    private List<BankTransaction> describe(UUID orgId, List<PaymentEvent> found) {
        LocalDate today = BusinessTime.today();
        Set<UUID> named = found.stream().map(PaymentEvent::getInvoiceId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, InvoiceRow> rows = invoices.findBalances(orgId, named).stream().map(b -> InvoiceRow.of(b, today))
                .collect(Collectors.toMap(InvoiceRow::id, Function.identity()));
        List<Payment> ofInvoices = payments.findConfirmed(orgId, named);
        Map<UUID, List<Payment>> ofEvents = payments.findConfirmedOfEvents(orgId,
                found.stream().map(PaymentEvent::getId).toList()).stream()
                .collect(Collectors.groupingBy(p -> p.getEvent().getId()));
        Map<UUID, String> names = users.findAllById(found.stream().map(PaymentEvent::getRejectedBy)
                .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
        return found.stream().map(e -> {
            List<MatchedPart> parts = ofEvents.getOrDefault(e.getId(), List.of()).stream()
                    .map(p -> new MatchedPart(p.getId(), p.getInvoice().getId(), p.getInvoice().getCode(),
                            p.getAmount())).toList();
            return new BankTransaction(e.getId(), e.getAmount(),
                    parts.stream().map(MatchedPart::amount).reduce(e.getAmount(), BigDecimal::subtract),
                    e.getContent(), e.getOccurredAt(), e.getStatus(), rows.get(e.getInvoiceId()),
                    recordedByHand(ofInvoices, e), parts, e.getRejectedAt(), names.get(e.getRejectedBy()),
                    e.getRejectReason());
        }).toList();
    }

    /** The owner may have seen the money on the phone and recorded it before the notification came. */
    private static boolean recordedByHand(List<Payment> confirmed, PaymentEvent event) {
        return confirmed.stream().anyMatch(p -> p.getInvoice().getId().equals(event.getInvoiceId())
                && p.getEvent() == null && p.getMethod() == PaymentMethod.TRANSFER
                && p.getAmount().compareTo(event.getAmount()) == 0);
    }

    private static Map<String, ?> snapshot(PaymentEvent e) {
        return Map.of("amount", e.getAmount(), "content", e.getContent(), "occurredAt", e.getOccurredAt().toString(),
                "status", e.getStatus(), "reason", Objects.requireNonNullElse(e.getRejectReason(), ""));
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Transfer not found");
    }
}
