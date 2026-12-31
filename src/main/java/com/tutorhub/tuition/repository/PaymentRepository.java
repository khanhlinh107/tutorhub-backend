package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.Payment;
import com.tutorhub.tuition.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @EntityGraph(attributePaths = {"invoice.enrollment.student", "invoice.enrollment.studyClass"})
    Optional<Payment> findByIdAndOrgId(UUID id, UUID orgId);

    /** Lets a caller lock the invoice before loading the payment. */
    @Query("select p.invoice.id from Payment p where p.id = :id and p.orgId = :orgId")
    Optional<UUID> findInvoiceId(UUID id, UUID orgId);

    /** Oldest first, including cancelled ones. */
    List<Payment> findByOrgIdAndInvoiceIdOrderByCreatedAt(UUID orgId, UUID invoiceId);

    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.orgId = :orgId and p.invoice.id = :invoiceId
              and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED""")
    BigDecimal sumConfirmed(UUID orgId, UUID invoiceId);

    /** How much of a bank transfer is recorded for invoices. */
    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.orgId = :orgId and p.event.id = :eventId
              and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED""")
    BigDecimal sumOfEvent(UUID orgId, UUID eventId);

    @Query("""
            select p from Payment p join fetch p.invoice
            where p.orgId = :orgId and p.event.id in :eventIds
              and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED
            order by p.createdAt""")
    List<Payment> findConfirmedOfEvents(UUID orgId, Collection<UUID> eventIds);

    @Query("""
            select p from Payment p
            where p.orgId = :orgId and p.invoice.id in :invoiceIds
              and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED""")
    List<Payment> findConfirmed(UUID orgId, Collection<UUID> invoiceIds);

    /** Money received from {@code from} to {@code to}; both days are inclusive. */
    @EntityGraph(attributePaths = {"invoice.enrollment.student", "invoice.enrollment.studyClass"})
    Page<Payment> findByOrgIdAndStatusAndPaidOnBetween(UUID orgId, PaymentStatus status, LocalDate from, LocalDate to,
            Pageable page);

    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.orgId = :orgId and p.paidOn between :from and :to
              and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED""")
    BigDecimal sumReceived(UUID orgId, LocalDate from, LocalDate to);

    /** Receipt numbers look like BL0001 and count per organization. */
    @Query("select coalesce(max(cast(substring(p.receiptNo, 3) as Integer)), 0) from Payment p where p.orgId = :orgId")
    int findLastReceiptNumber(UUID orgId);
}
