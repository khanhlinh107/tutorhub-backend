package com.tutorhub.tuition.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.tuition.dto.FeeDtos.ClassFees;
import com.tutorhub.tuition.dto.FeeDtos.CurrentFee;
import com.tutorhub.tuition.dto.FeeDtos.FeePolicyResponse;
import com.tutorhub.tuition.dto.FeeDtos.SetFeeRequest;
import com.tutorhub.tuition.entity.FeePolicy;
import com.tutorhub.tuition.entity.FeeTerms;
import com.tutorhub.tuition.repository.FeePolicyRepository;
import com.tutorhub.tuition.repository.InvoiceRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prices of classes. A new price starts with a month that has no issued invoice, so it never changes the past. */
@Service
@Transactional(readOnly = true)
public class FeePolicyService {

    /** Catches mistyped years; lessons cannot be planned further away either. */
    private static final int MAX_YEARS = 1;

    private final FeePolicyRepository policies;
    private final InvoiceRepository invoices;
    private final ClassService classes;
    private final AuditService audit;

    public FeePolicyService(FeePolicyRepository policies, InvoiceRepository invoices, ClassService classes,
            AuditService audit) {
        this.policies = policies;
        this.invoices = invoices;
        this.classes = classes;
        this.audit = audit;
    }

    /** This month's price of every class that has one. */
    public List<CurrentFee> current(UUID orgId) {
        return termsFor(orgId, thisMonth()).entrySet().stream()
                .map(e -> new CurrentFee(e.getKey(), e.getValue().feeType(), e.getValue().unitPrice())).toList();
    }

    /** The price in force per class; classes without one are missing. */
    Map<UUID, FeeTerms> termsFor(UUID orgId, YearMonth month) {
        return policies.findByOrgIdAndEffectiveFromLessThanEqualOrderByEffectiveFrom(orgId, month.atDay(1)).stream()
                .collect(Collectors.toMap(p -> p.getStudyClass().getId(), FeePolicy::getTerms, (old, newer) -> newer));
    }

    public ClassFees get(CurrentUser user, UUID classId) {
        classes.requireVisible(user, classId);
        return describe(user.orgId(), classId);
    }

    @Transactional
    public ClassFees set(CurrentUser user, UUID classId, SetFeeRequest request) {
        StudyClass studyClass = classes.lockVisible(user, classId);
        YearMonth from = request.from();
        if (from.isBefore(thisMonth().minusYears(MAX_YEARS)) || from.isAfter(thisMonth().plusYears(MAX_YEARS))) {
            throw ApiException.badRequest("INVALID_FEE_START", "The price must start within a year of today");
        }
        List<FeePolicy> existing = policies.findByOrgIdAndStudyClassIdOrderByEffectiveFromDesc(user.orgId(), classId);
        requireNothingIssued(user.orgId(), classId, from, existing);

        FeePolicy policy = existing.stream().filter(p -> p.getFrom().equals(from)).findFirst().orElse(null);
        Map<String, ?> before = policy == null ? null : snapshot(policy);
        if (policy == null) {
            policy = new FeePolicy(studyClass, from);
        }
        policy.setTerms(new FeeTerms(request.feeType(), request.unitPrice().setScale(0), request.excusedAbsenceRule()));
        policies.saveAndFlush(policy);
        Map<String, ?> after = snapshot(policy);
        if (!after.equals(before)) {
            audit.record(user, user.orgId(), "FEE_POLICY_SET", "class", classId, before, after);
        }
        return describe(user.orgId(), classId);
    }

    /** The new price would apply until the next one starts, so all of these months must still be open. */
    private void requireNothingIssued(UUID orgId, UUID classId, YearMonth from, List<FeePolicy> existing) {
        LocalDate last = existing.stream().map(FeePolicy::getFrom).filter(m -> m.isAfter(from))
                .min(YearMonth::compareTo).map(next -> next.atDay(1).minusDays(1))
                .orElse(thisMonth().plusYears(MAX_YEARS + 1).atEndOfMonth());
        if (invoices.existsIssued(orgId, classId, from.atDay(1), last)) {
            throw ApiException.conflict("PERIOD_ALREADY_ISSUED",
                    "Invoices were already issued for a month this price would apply to");
        }
    }

    private ClassFees describe(UUID orgId, UUID classId) {
        List<FeePolicyResponse> all = policies.findByOrgIdAndStudyClassIdOrderByEffectiveFromDesc(orgId, classId)
                .stream().map(FeePolicyResponse::of).toList();
        YearMonth thisMonth = thisMonth();
        return new ClassFees(all.stream().filter(p -> !p.from().isAfter(thisMonth)).findFirst().orElse(null), all,
                invoices.findLastIssuedPeriod(orgId, classId).map(d -> YearMonth.from(d).plusMonths(1)).orElse(null));
    }

    private static YearMonth thisMonth() {
        return YearMonth.from(BusinessTime.today());
    }

    private static Map<String, ?> snapshot(FeePolicy p) {
        return Map.of("className", p.getStudyClass().getName(), "from", p.getFrom().toString(),
                "feeType", p.getTerms().feeType(), "unitPrice", p.getTerms().unitPrice(),
                "excusedAbsenceRule", p.getTerms().excusedAbsenceRule());
    }
}
