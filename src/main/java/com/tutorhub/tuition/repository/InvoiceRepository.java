package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.entity.InvoiceAdjustment;
import com.tutorhub.tuition.entity.InvoiceStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    /** Selects {@link Balance} rows; append the conditions. */
    String BALANCES = """
            select i.id as id, i.code as code, i.status as status, i.periodStart as period, i.dueDate as dueDate,
                   i.totalAmount as total, c.id as classId, c.name as className, c.subject as subject,
                   e.id as enrollmentId, s.id as studentId, s.code as studentCode, s.fullName as studentName,
                   (select coalesce(sum(p.amount), 0) from Payment p where p.invoice = i
                      and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED) as paid
            from Invoice i join i.enrollment e join e.student s join e.studyClass c
            """;

    @EntityGraph(attributePaths = {"enrollment.student", "enrollment.studyClass", "adjustments.adjusted"})
    Optional<Invoice> findByIdAndOrgId(UUID id, UUID orgId);

    /** Lets a caller lock the class before loading the invoice. */
    @Query("select i.enrollment.studyClass.id from Invoice i where i.id = :id and i.orgId = :orgId")
    Optional<UUID> findClassId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Invoice> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Invoice> findForUpdateByOrgIdAndCode(UUID orgId, String code);

    /** Who already has a draft or an issued invoice for one month. */
    @Query("""
            select e.studyClass.id as classId, e.id as enrollmentId, i.status as status
            from Invoice i join i.enrollment e
            where i.orgId = :orgId and e.studyClass.id in :classIds and i.periodStart = :period
              and i.liveMarker = true""")
    List<Live> findLive(UUID orgId, Collection<UUID> classIds, LocalDate period);

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from InvoiceAdjustment a where a.orgId = :orgId and a.invoice.id in (
              select i.id from Invoice i
              where i.orgId = :orgId and i.enrollment.studyClass.id in :classIds and i.periodStart = :period
                and i.status = com.tutorhub.tuition.entity.InvoiceStatus.DRAFT)""")
    void deleteDraftAdjustments(UUID orgId, Collection<UUID> classIds, LocalDate period);

    /** Call {@link #deleteDraftAdjustments} first. */
    @Modifying
    @Query("""
            delete from Invoice i
            where i.orgId = :orgId and i.periodStart = :period
              and i.status = com.tutorhub.tuition.entity.InvoiceStatus.DRAFT
              and i.enrollment.id in (select e.id from Enrollment e where e.studyClass.id in :classIds)""")
    void deleteDrafts(UUID orgId, Collection<UUID> classIds, LocalDate period);

    /** The highest running number of a month; codes look like HP01270002. */
    @Query("""
            select coalesce(max(cast(substring(i.code, 7) as Integer)), 0) from Invoice i
            where i.orgId = :orgId and i.periodStart = :period""")
    int findLastNumber(UUID orgId, LocalDate period);

    /** Issued invoices in a range of months; both ends are inclusive. */
    @Query("""
            select count(i) > 0 from Invoice i
            where i.orgId = :orgId and i.enrollment.studyClass.id = :classId and i.periodStart >= :from
              and i.periodStart <= :to and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED""")
    boolean existsIssued(UUID orgId, UUID classId, LocalDate from, LocalDate to);

    @Query("""
            select max(i.periodStart) from Invoice i
            where i.orgId = :orgId and i.enrollment.studyClass.id = :classId
              and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED""")
    Optional<LocalDate> findLastIssuedPeriod(UUID orgId, UUID classId);

    /** Months of these classes with an issued invoice, before {@code period}. */
    @Query("""
            select distinct i.enrollment.studyClass.id as classId, i.periodStart as period from Invoice i
            where i.orgId = :orgId and i.enrollment.studyClass.id in :classIds and i.periodStart < :period
              and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED""")
    List<IssuedMonth> findIssuedMonths(UUID orgId, Collection<UUID> classIds, LocalDate period);

    /**
     * Issued invoices before {@code period} whose amount may be different today, because attendance or the enrollment
     * was saved after they had been issued. Recalculating only these keeps a new month fast after years of history.
     */
    @Query("""
            select i from Invoice i join fetch i.enrollment e join fetch e.student join fetch e.studyClass c
            where i.orgId = :orgId and c.id in :classIds and i.periodStart < :period
              and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED
              and (e.updatedAt >= i.issuedAt or exists (
                   select 1 from Attendance a join a.session s left join s.makeupOf o
                   where a.enrollment = e and a.updatedAt >= i.issuedAt
                     and coalesce(o.originalDate, s.originalDate) >= i.periodStart
                     and coalesce(o.originalDate, s.originalDate) < i.periodStart + 1 month))
            order by i.periodStart""")
    List<Invoice> findPossiblyChanged(UUID orgId, Collection<UUID> classIds, LocalDate period);

    /** What later invoices have already charged or given back for each of these invoices. */
    @Query("""
            select a.adjusted.id as invoiceId, sum(a.amount) as amount from InvoiceAdjustment a
            where a.orgId = :orgId and a.adjusted.id in :invoiceIds
              and a.invoice.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED
            group by a.adjusted.id""")
    List<Adjusted> sumAdjustments(UUID orgId, Collection<UUID> invoiceIds);

    /** Corrections of this invoice in later invoices that still count. */
    @Query("""
            select a from InvoiceAdjustment a join fetch a.invoice i
            where a.orgId = :orgId and a.adjusted.id = :invoiceId
              and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED
            order by i.periodStart""")
    List<InvoiceAdjustment> findAdjustmentsOf(UUID orgId, UUID invoiceId);

    /** Every invoice of one month with what has been paid. */
    @Query(BALANCES + "where i.orgId = :orgId and i.periodStart = :period order by i.code")
    List<Balance> findBalances(UUID orgId, LocalDate period);

    @Query(BALANCES + "where i.orgId = :orgId and i.id in :ids")
    List<Balance> findBalances(UUID orgId, Collection<UUID> ids);

    @Query(BALANCES + "where i.orgId = :orgId and s.id = :studentId order by i.periodStart desc, i.code desc")
    List<Balance> findBalancesOfStudent(UUID orgId, UUID studentId);

    /** Issued invoices of every month that are not fully paid, longest overdue first. */
    @Query(BALANCES + """
            where i.orgId = :orgId and i.status = com.tutorhub.tuition.entity.InvoiceStatus.ISSUED
              and i.totalAmount > (select coalesce(sum(p.amount), 0) from Payment p where p.invoice = i
                      and p.status = com.tutorhub.tuition.entity.PaymentStatus.CONFIRMED)
            order by i.dueDate, i.code""")
    List<Balance> findOwing(UUID orgId);

    interface Live {

        UUID getClassId();

        UUID getEnrollmentId();

        InvoiceStatus getStatus();
    }

    interface IssuedMonth {

        UUID getClassId();

        LocalDate getPeriod();
    }

    interface Adjusted {

        UUID getInvoiceId();

        BigDecimal getAmount();
    }

    interface Balance {

        UUID getId();

        String getCode();

        InvoiceStatus getStatus();

        LocalDate getPeriod();

        LocalDate getDueDate();

        BigDecimal getTotal();

        BigDecimal getPaid();

        UUID getClassId();

        String getClassName();

        String getSubject();

        UUID getEnrollmentId();

        UUID getStudentId();

        String getStudentCode();

        String getStudentName();
    }
}
