package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.Payment;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    /** Receipt numbers look like BL0001 and count per organization. */
    @Query("select coalesce(max(cast(substring(p.receiptNo, 3) as Integer)), 0) from Payment p where p.orgId = :orgId")
    int findLastReceiptNumber(UUID orgId);
}
