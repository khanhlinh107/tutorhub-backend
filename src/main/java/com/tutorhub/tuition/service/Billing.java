package com.tutorhub.tuition.service;

import com.tutorhub.common.text.PersonNames;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.repository.AttendanceRepository;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.schedule.service.Roster;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.tuition.dto.InvoiceDtos.MissingLesson;
import com.tutorhub.tuition.entity.Calculation;
import com.tutorhub.tuition.entity.Calculation.Adjustment;
import com.tutorhub.tuition.entity.FeeTerms;
import com.tutorhub.tuition.entity.Invoice;
import com.tutorhub.tuition.entity.InvoiceLesson;
import com.tutorhub.tuition.entity.InvoiceStatus;
import com.tutorhub.tuition.repository.InvoiceRepository;
import com.tutorhub.tuition.repository.InvoiceRepository.Live;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Works out the invoices of a month from lessons, attendance, prices and earlier invoices. It only reads, and both
 * the preview and the batch use it, so what the owner checked is what gets issued.
 */
@Component
class Billing {

    private final EnrollmentRepository enrollments;
    private final ClassSessionRepository sessions;
    private final AttendanceRepository attendance;
    private final Roster roster;
    private final FeePolicyService policies;
    private final InvoiceRepository invoices;

    Billing(EnrollmentRepository enrollments, ClassSessionRepository sessions, AttendanceRepository attendance,
            Roster roster, FeePolicyService policies, InvoiceRepository invoices) {
        this.enrollments = enrollments;
        this.sessions = sessions;
        this.attendance = attendance;
        this.roster = roster;
        this.policies = policies;
        this.invoices = invoices;
    }

    record Bill(Enrollment enrollment, Calculation calculation) {
    }

    /**
     * @param terms the price for the month, or null
     * @param toIssue students who need an invoice, also when it cannot be calculated yet
     * @param bills their invoices, sorted by given name; empty without a price
     */
    record ClassBills(StudyClass studyClass, FeeTerms terms, int lessons, int issued, int drafts, int toIssue,
            List<Bill> bills, List<MissingLesson> missing) {

        BigDecimal total() {
            return bills.stream().map(b -> b.calculation().total()).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    private record Period(UUID classId, YearMonth month) {
    }

    /** In the order of {@code classes}. */
    List<ClassBills> prepare(UUID orgId, YearMonth month, List<StudyClass> classes) {
        if (classes.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = classes.stream().map(StudyClass::getId).toList();
        Map<UUID, List<Enrollment>> enrolled = enrollments.findByOrgIdAndStudyClassIdIn(orgId, ids).stream()
                .sorted(Comparator.comparing(e -> e.getStudent().getFullName(), PersonNames.BY_GIVEN_NAME))
                .collect(Collectors.groupingBy(e -> e.getStudyClass().getId()));
        Map<UUID, FeeTerms> terms = policies.termsFor(orgId, month);
        Map<UUID, List<Live>> live = invoices.findLive(orgId, ids, month.atDay(1)).stream()
                .collect(Collectors.groupingBy(Live::getClassId));
        List<Invoice> changed = invoices.findPossiblyChanged(orgId, ids, month.atDay(1));

        Map<Period, ClassMonth> months = load(orgId, month, ids, changed);
        Map<UUID, List<Adjustment>> corrections = corrections(orgId, changed, months);
        return classes.stream().map(c -> {
            List<Enrollment> students = enrolled.getOrDefault(c.getId(), List.of());
            List<MissingLesson> missing = months.entrySet().stream().filter(e -> e.getKey().classId().equals(c.getId()))
                    .flatMap(e -> missing(e.getValue(), students).stream())
                    .sorted(Comparator.comparing(MissingLesson::date)).toList();
            return bills(c, terms.get(c.getId()), months.get(new Period(c.getId(), month)), students,
                    live.getOrDefault(c.getId(), List.of()), corrections, missing);
        }).toList();
    }

    private static ClassBills bills(StudyClass studyClass, FeeTerms terms, ClassMonth month, List<Enrollment> students,
            List<Live> live, Map<UUID, List<Adjustment>> corrections, List<MissingLesson> missing) {
        Set<UUID> issued = live.stream().filter(i -> i.getStatus() == InvoiceStatus.ISSUED)
                .map(Live::getEnrollmentId).collect(Collectors.toSet());
        int toIssue = 0;
        List<Bill> bills = new ArrayList<>();
        for (Enrollment e : students) {
            if (issued.contains(e.getId())) {
                continue;
            }
            List<Adjustment> pending = corrections.getOrDefault(e.getId(), List.of());
            boolean covered = month.covers(e);
            if (terms == null) {
                toIssue += covered ? 1 : 0;
                continue;
            }
            Calculation calculation = calculate(e, terms, month, pending);
            // Also at 0 VND: a later correction of the month needs an invoice to refer to
            if (covered || calculation.total().signum() > 0) {
                toIssue++;
                bills.add(new Bill(e, calculation));
            }
        }
        return new ClassBills(studyClass, terms, month.lessons().size(), issued.size(), live.size() - issued.size(),
                toIssue, bills, missing);
    }

    private static Calculation calculate(Enrollment e, FeeTerms terms, ClassMonth month, List<Adjustment> pending) {
        List<InvoiceLesson> lessons = month.of(e, terms.excusedAbsenceRule());
        Tuition.Charge charge = Tuition.charge(terms, month.lessons().size(), charged(lessons), e.getDiscount());
        List<BigDecimal> fitting = Tuition.fit(charge.net(), pending.stream().map(Adjustment::amount).toList());
        List<Adjustment> adjustments = new ArrayList<>();
        for (int i = 0; i < pending.size(); i++) {
            if (fitting.get(i).signum() != 0) {
                adjustments.add(new Adjustment(pending.get(i).of(), fitting.get(i)));
            }
        }
        return new Calculation(terms, e.getDiscount(), month.lessons().size(), lessons, charge.tuition(),
                charge.discount(), adjustments);
    }

    private static int charged(List<InvoiceLesson> lessons) {
        return (int) lessons.stream().filter(InvoiceLesson::charged).count();
    }

    /**
     * What earlier months should have cost with today's attendance, minus what was charged for them so far. Prices and
     * discounts come from the old invoice.
     */
    private Map<UUID, List<Adjustment>> corrections(UUID orgId, List<Invoice> changed, Map<Period, ClassMonth> months) {
        if (changed.isEmpty()) {
            return Map.of();
        }
        Map<UUID, BigDecimal> adjusted = invoices
                .sumAdjustments(orgId, changed.stream().map(Invoice::getId).toList()).stream()
                .collect(Collectors.toMap(InvoiceRepository.Adjusted::getInvoiceId,
                        InvoiceRepository.Adjusted::getAmount));
        Map<UUID, List<Adjustment>> result = new HashMap<>();
        for (Invoice invoice : changed) {
            Enrollment e = invoice.getEnrollment();
            ClassMonth month = months.get(new Period(e.getStudyClass().getId(), invoice.getMonth()));
            int charged = charged(month.of(e, invoice.getTerms().excusedAbsenceRule()));
            BigDecimal difference = Tuition
                    .charge(invoice.getTerms(), month.lessons().size(), charged, invoice.getDiscount()).net()
                    .subtract(invoice.ownAmount())
                    .subtract(adjusted.getOrDefault(invoice.getId(), BigDecimal.ZERO));
            if (difference.signum() != 0) {
                result.computeIfAbsent(e.getId(), id -> new ArrayList<>()).add(new Adjustment(invoice, difference));
            }
        }
        return result;
    }

    /** The month itself for every class, plus the earlier issued months that may have changed. */
    private Map<Period, ClassMonth> load(UUID orgId, YearMonth month, List<UUID> classIds, List<Invoice> changed) {
        Set<Period> earlier = changed.stream()
                .map(i -> new Period(i.getStudyClass().getId(), i.getMonth())).collect(Collectors.toSet());
        List<ClassSession> unmarked = sessions.findUnmarkedBefore(orgId, classIds, month.atDay(1), Instant.now());
        if (!unmarked.isEmpty()) {
            Set<Period> issued = invoices.findIssuedMonths(orgId, classIds, month.atDay(1)).stream()
                    .map(m -> new Period(m.getClassId(), YearMonth.from(m.getPeriod()))).collect(Collectors.toSet());
            unmarked.stream().map(s -> new Period(s.getStudyClass().getId(), YearMonth.from(
                            s.getMakeupOf() == null ? s.getOriginalDate() : s.getMakeupOf().getOriginalDate())))
                    .filter(issued::contains).forEach(earlier::add);
        }
        Map<YearMonth, Set<UUID>> wanted = new HashMap<>();
        wanted.put(month, new HashSet<>(classIds));
        earlier.forEach(p -> wanted.computeIfAbsent(p.month(), m -> new HashSet<>()).add(p.classId()));
        Map<Period, ClassMonth> result = new HashMap<>();
        wanted.forEach((m, ids) -> result.putAll(load(orgId, m, ids)));
        return result;
    }

    private Map<Period, ClassMonth> load(UUID orgId, YearMonth month, Collection<UUID> classIds) {
        List<ClassSession> planned = sessions.findPlanned(orgId, classIds, month.atDay(1), month.atEndOfMonth());
        List<UUID> ids = new ArrayList<>(planned.stream().map(ClassSession::getId).toList());
        List<ClassSession> makeups = ids.isEmpty() ? List.of()
                : sessions.findByOrgIdAndMakeupOfIdInOrderByStartsAt(orgId, ids);
        makeups.forEach(m -> ids.add(m.getId()));
        Map<UUID, Map<UUID, AttendanceStatus>> marks = ids.isEmpty() ? Map.of()
                : attendance.findMarks(orgId, ids).stream().collect(Collectors.groupingBy(
                        AttendanceRepository.Mark::getSessionId, Collectors.toMap(
                                AttendanceRepository.Mark::getEnrollmentId, AttendanceRepository.Mark::getStatus)));
        Map<UUID, List<ClassSession>> makeupsOf = makeups.stream()
                .collect(Collectors.groupingBy(m -> m.getMakeupOf().getId()));
        Map<UUID, List<ClassSession>> lessons = planned.stream()
                .collect(Collectors.groupingBy(s -> s.getStudyClass().getId()));
        return classIds.stream().collect(Collectors.toMap(id -> new Period(id, month),
                id -> new ClassMonth(lessons.getOrDefault(id, List.of()), makeupsOf, marks)));
    }

    /** Planned lessons must have attendance; make-up lessons only once they are over. */
    private List<MissingLesson> missing(ClassMonth month, List<Enrollment> students) {
        List<MissingLesson> missing = new ArrayList<>();
        for (ClassSession session : month.lessons()) {
            add(missing, session, session.getOriginalDate(), month.unmarked(session, students));
            month.makeups().getOrDefault(session.getId(), List.of()).stream()
                    .filter(m -> m.getStatus() == SessionStatus.SCHEDULED && m.getEndsAt().isBefore(Instant.now()))
                    .forEach(m -> add(missing, m, session.getOriginalDate(), roster.of(m).size()));
        }
        return missing;
    }

    private static void add(List<MissingLesson> missing, ClassSession session, LocalDate original,
            int students) {
        if (students > 0) {
            missing.add(new MissingLesson(session.getId(), session.getDate(), original, session.getMakeupOf() != null,
                    students));
        }
    }
}
