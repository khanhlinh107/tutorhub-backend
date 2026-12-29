package com.tutorhub.organization.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.organization.dto.OrganizationResponse;
import com.tutorhub.organization.dto.OrganizationResponse.Usage;
import com.tutorhub.organization.dto.UpdateOrganizationRequest;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private static final int SLUG_BASE_LENGTH = 60;

    private final OrganizationRepository organizations;
    private final PlanService plans;
    private final AuditService audit;
    private final StudyClassRepository classes;
    private final StudentRepository students;

    public OrganizationService(OrganizationRepository organizations, PlanService plans, AuditService audit,
            StudyClassRepository classes, StudentRepository students) {
        this.organizations = organizations;
        this.plans = plans;
        this.audit = audit;
        this.classes = classes;
        this.students = students;
    }

    @Transactional
    public Organization create(String name) {
        return organizations.save(new Organization(name.strip(), newSlug(name)));
    }

    public Organization getEntity(UUID orgId) {
        return organizations.findById(orgId).orElseThrow(() -> new NotFoundException("Organization not found"));
    }

    public OrganizationResponse get(UUID orgId) {
        return response(getEntity(orgId));
    }

    @Transactional
    public OrganizationResponse update(CurrentUser user, UpdateOrganizationRequest request) {
        Organization org = getEntity(user.orgId());
        Map<String, ?> before = snapshot(org);
        if (request.name() != null) {
            org.setName(request.name().strip());
        }
        if (request.model() != null && request.model() != org.getModel()) {
            if (request.model() == OrganizationModel.CENTER) {
                plans.requireFeature(org.getId(), Feature.MULTI_TEACHER);
            }
            org.setModel(request.model());
        }
        if (request.bankAccount() != null) {
            UpdateOrganizationRequest.BankAccount bank = request.bankAccount();
            org.setBankAccount(bank.bin(), bank.accountNo(), bank.accountName().strip());
        }
        audit.record(user, org.getId(), "ORGANIZATION_UPDATED", "organization", org.getId(), before, snapshot(org));
        return response(org);
    }

    private OrganizationResponse response(Organization org) {
        return OrganizationResponse.of(org, plans.summary(org.getId()), new Usage(
                classes.countByOrgIdAndStatusNot(org.getId(), ClassStatus.CLOSED),
                students.countByOrgIdAndStatus(org.getId(), ProfileStatus.ACTIVE)));
    }

    private static Map<String, ?> snapshot(Organization o) {
        return Map.of("name", o.getName(), "model", o.getModel(),
                "bankBin", String.valueOf(o.getBankBin()), "bankAccountNo", String.valueOf(o.getBankAccountNo()),
                "bankAccountName", String.valueOf(o.getBankAccountName()));
    }

    /** Readable part from the name plus a random suffix, so equal names never collide. */
    static String newSlug(String name) {
        String base = SearchText.normalize(name).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.length() > SLUG_BASE_LENGTH) {
            base = base.substring(0, SLUG_BASE_LENGTH).replaceAll("-$", "");
        }
        return (base.isEmpty() ? "lop" : base) + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
