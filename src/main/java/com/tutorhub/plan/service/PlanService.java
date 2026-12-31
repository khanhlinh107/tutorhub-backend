package com.tutorhub.plan.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.plan.dto.PlanSummary;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.entity.Plan;
import com.tutorhub.plan.entity.PlanCode;
import com.tutorhub.plan.entity.Subscription;
import com.tutorhub.plan.repository.PlanRepository;
import com.tutorhub.plan.repository.SubscriptionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Decides what an organization may use. The plan is always read from the database, never from the JWT. */
@Service
@Transactional(readOnly = true, noRollbackFor = ApiException.class)
public class PlanService {

    private final PlanRepository plans;
    private final SubscriptionRepository subscriptions;
    private final OrganizationRepository organizations;
    private final AuditService audit;

    public PlanService(PlanRepository plans, SubscriptionRepository subscriptions,
            OrganizationRepository organizations, AuditService audit) {
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.organizations = organizations;
        this.audit = audit;
    }

    public PlanCode currentPlan(UUID orgId) {
        return running(orgId).map(Subscription::getPlanCode).orElse(PlanCode.FREE);
    }

    public PlanSummary summary(UUID orgId) {
        Optional<Subscription> running = running(orgId);
        PlanCode code = running.map(Subscription::getPlanCode).orElse(PlanCode.FREE);
        Plan plan = plans.findById(code).orElseThrow();
        return new PlanSummary(code, running.map(Subscription::getEndsAt).orElse(null),
                plan.getMaxClasses(), plan.getMaxStudents(),
                Arrays.stream(Feature.values()).filter(f -> f.includedIn(code)).toList());
    }

    public void requireFeature(UUID orgId, Feature feature) {
        if (!feature.includedIn(currentPlan(orgId))) {
            throw ApiException.forbidden("PLAN_UPGRADE_REQUIRED", "The current plan does not include this feature");
        }
    }

    /** Teachers and rooms need both the Business plan and the CENTER model. */
    public void requireCenterFeature(Organization organization, Feature feature) {
        requireFeature(organization.getId(), feature);
        if (organization.getModel() != OrganizationModel.CENTER) {
            throw ApiException.forbidden("CENTER_MODEL_REQUIRED", "This feature is only available for centers");
        }
    }

    public boolean hasCenterFeature(Organization organization, Feature feature) {
        return organization.getModel() == OrganizationModel.CENTER
                && feature.includedIn(currentPlan(organization.getId()));
    }

    /** Call before creating or reopening a class. {@code used} runs after the organization is locked. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireClassSlot(UUID orgId, LongSupplier used) {
        requireSlot(orgId, Plan::getMaxClasses, used);
    }

    /** Call before creating or restoring a student. {@code used} runs after the organization is locked. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireStudentSlot(UUID orgId, LongSupplier used) {
        requireSlot(orgId, Plan::getMaxStudents, used);
    }

    /** The lock makes simultaneous requests count one after another, so they cannot both take the last slot. */
    private void requireSlot(UUID orgId, Function<Plan, Integer> limit, LongSupplier used) {
        organizations.findForUpdateById(orgId).orElseThrow(() -> new NotFoundException("Organization not found"));
        Integer max = limit.apply(plans.findById(currentPlan(orgId)).orElseThrow());
        if (max != null && used.getAsLong() >= max) {
            throw ApiException.conflict("PLAN_LIMIT_REACHED", "The current plan does not allow more of these");
        }
    }

    /**
     * Activates a paid plan. The same plan extends the current end date; a different plan starts now
     * and replaces the running one.
     */
    @Transactional
    public PlanSummary activate(CurrentUser admin, UUID orgId, PlanCode code, int months, String note) {
        if (code == PlanCode.FREE) {
            throw ApiException.badRequest("INVALID_PLAN", "Only paid plans can be activated");
        }
        organizations.findForUpdateById(orgId).orElseThrow(() -> new NotFoundException("Organization not found"));

        // Databases keep microseconds and may round up, which would put the start slightly in the future.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PlanCode before = currentPlan(orgId);
        Instant base = running(orgId).filter(s -> s.getPlanCode() == code).map(Subscription::getEndsAt).orElse(now);
        subscriptions.findByOrgIdAndActiveMarkerTrue(orgId).ifPresent(old -> {
            old.close();
            subscriptions.saveAndFlush(old); // free the unique marker before inserting the new row
        });
        Subscription created = subscriptions.save(new Subscription(orgId, code,
                plans.findById(code).orElseThrow().getMonthlyPrice(), now,
                base.atZone(BusinessTime.ZONE).plusMonths(months).toInstant(), admin.userId(), note));
        audit.record(admin, orgId, "PLAN_ACTIVATED", "subscription", created.getId(),
                Map.of("plan", before), Map.of("plan", code, "endsAt", created.getEndsAt().toString()));
        return summary(orgId);
    }

    private Optional<Subscription> running(UUID orgId) {
        Instant now = Instant.now();
        return subscriptions.findByOrgIdAndActiveMarkerTrue(orgId)
                .filter(s -> !s.getStartsAt().isAfter(now) && s.getEndsAt().isAfter(now));
    }
}
