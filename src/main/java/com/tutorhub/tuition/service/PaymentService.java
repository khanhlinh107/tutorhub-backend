package com.tutorhub.tuition.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.tuition.dto.PaymentDtos.CancelPaymentRequest;
import com.tutorhub.tuition.dto.PaymentDtos.Receipt;
import com.tutorhub.tuition.dto.PaymentDtos.RecordPaymentRequest;
import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.entity.InvoiceStatus;
import com.tutorhub.tuition.entity.Payment;
import com.tutorhub.tuition.entity.PaymentStatus;
import com.tutorhub.tuition.repository.InvoiceRepository;
import com.tutorhub.tuition.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Money received for invoices, with a receipt for every payment. */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final AuditService audit;

    public PaymentService(PaymentRepository payments, InvoiceRepository invoices, OrganizationRepository organizations,
            UserRepository users, AuditService audit) {
        this.payments = payments;
        this.invoices = invoices;
        this.organizations = organizations;
        this.users = users;
        this.audit = audit;
    }

    /** Locks the organization, because receipt numbers count up, and the invoice, so payments cannot exceed it. */
    @Transactional
    public Receipt record(CurrentUser user, UUID invoiceId, RecordPaymentRequest request) {
        Organization organization = organizations.findForUpdateById(user.orgId()).orElseThrow();
        Invoice invoice = invoices.findForUpdateByIdAndOrgId(invoiceId, user.orgId())
                .orElseThrow(() -> new NotFoundException("Invoice not found"));
        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            throw ApiException.conflict("INVOICE_NOT_ISSUED", "Only an issued invoice can be paid");
        }
        LocalDate today = BusinessTime.today();
        if (request.paidOn().isAfter(today) || request.paidOn().isBefore(invoice.getMonth().atDay(1))) {
            throw ApiException.badRequest("INVALID_PAID_ON",
                    "The day must be between the start of the invoiced month and today");
        }
        BigDecimal remaining = invoice.getTotalAmount().subtract(payments.sumConfirmed(user.orgId(), invoiceId));
        if (remaining.compareTo(request.expectedRemaining()) != 0) {
            throw ApiException.conflict("REMAINING_CHANGED", "The amount owed changed; check whether it was recorded");
        }
        if (request.amount().compareTo(remaining) > 0) {
            throw ApiException.badRequest("PAYMENT_TOO_HIGH", "The payment is higher than the amount owed");
        }
        BigDecimal amount = request.amount().setScale(0);
        Payment payment = payments.save(new Payment(invoice, nextReceiptNo(user.orgId()), request.method(), amount,
                remaining.subtract(amount), request.paidOn(), blankToNull(request.note()), user.userId()));
        audit.record(user, user.orgId(), "PAYMENT_RECORDED", "payment", payment.getId(), null, snapshot(payment));
        return describe(organization, payment);
    }

    /** For a payment that was recorded by mistake. The row and its receipt number stay as history. */
    @Transactional
    public Receipt cancel(CurrentUser user, UUID id, CancelPaymentRequest request) {
        if (request.status() != PaymentStatus.CANCELLED) {
            throw ApiException.badRequest("INVALID_PAYMENT_CHANGE", "A payment can only be cancelled");
        }
        UUID invoiceId = payments.findInvoiceId(id, user.orgId()).orElseThrow(PaymentService::notFound);
        invoices.findForUpdateByIdAndOrgId(invoiceId, user.orgId()).orElseThrow(PaymentService::notFound);
        Payment payment = payments.findByIdAndOrgId(id, user.orgId()).orElseThrow(PaymentService::notFound);
        if (payment.getStatus() == PaymentStatus.CANCELLED) {
            throw ApiException.conflict("PAYMENT_CANCELLED", "The payment is already cancelled");
        }
        Map<String, ?> before = snapshot(payment);
        payment.cancel(user.userId(), Instant.now(), request.reason().strip());
        audit.record(user, user.orgId(), "PAYMENT_CANCELLED", "payment", id, before, snapshot(payment));
        return describe(organizations.findById(user.orgId()).orElseThrow(), payment);
    }

    public Receipt receipt(CurrentUser user, UUID id) {
        return describe(organizations.findById(user.orgId()).orElseThrow(),
                payments.findByIdAndOrgId(id, user.orgId()).orElseThrow(PaymentService::notFound));
    }

    private String nextReceiptNo(UUID orgId) {
        return Payment.RECEIPT_PREFIX + "%04d".formatted(payments.findLastReceiptNumber(orgId) + 1);
    }

    private Receipt describe(Organization organization, Payment p) {
        Invoice invoice = p.getInvoice();
        return new Receipt(p.getId(), p.getReceiptNo(), p.getStatus(), organization.getName(), invoice.getId(),
                invoice.getCode(), invoice.getMonth(), invoice.getStudyClass().getName(),
                invoice.getEnrollment().getStudent().getCode(), invoice.getEnrollment().getStudent().getFullName(),
                p.getMethod(), p.getAmount(), p.getRemainingAfter(), p.getPaidOn(), p.getNote(), p.getCreatedAt(),
                users.findById(p.getRecordedBy()).map(User::getFullName).orElse(null), p.getCancelledAt(),
                p.getCancelReason());
    }

    private static Map<String, ?> snapshot(Payment p) {
        return Map.of("receiptNo", p.getReceiptNo(), "invoiceCode", p.getInvoice().getCode(), "studentName",
                p.getInvoice().getEnrollment().getStudent().getFullName(), "amount", p.getAmount(), "method",
                p.getMethod(), "paidOn", p.getPaidOn().toString(), "status", p.getStatus(), "reason",
                Objects.requireNonNullElse(p.getCancelReason(), ""));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Payment not found");
    }
}
