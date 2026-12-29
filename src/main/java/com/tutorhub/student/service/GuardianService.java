package com.tutorhub.student.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.repository.InvitationRepository;
import com.tutorhub.organization.service.InvitationService;
import com.tutorhub.student.dto.GuardianDtos.AccountStatus;
import com.tutorhub.student.dto.GuardianDtos.GuardianProfile;
import com.tutorhub.student.dto.GuardianDtos.GuardianResponse;
import com.tutorhub.student.dto.GuardianDtos.LinkGuardianRequest;
import com.tutorhub.student.dto.GuardianDtos.StudentRef;
import com.tutorhub.student.dto.GuardianDtos.UpdateGuardianRequest;
import com.tutorhub.student.dto.StudentDtos.LinkedGuardian;
import com.tutorhub.student.entity.Guardian;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.entity.StudentGuardian;
import com.tutorhub.student.repository.GuardianRepository;
import com.tutorhub.student.repository.StudentGuardianRepository;
import com.tutorhub.student.repository.StudentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Guardians and their links to students. Owner only; every lookup is scoped by the caller's organization. */
@Service
@Transactional(readOnly = true)
public class GuardianService {

    private final GuardianRepository guardians;
    private final StudentGuardianRepository links;
    private final StudentRepository students;
    private final InvitationRepository invitations;
    private final InvitationService invitationService;
    private final AuditService audit;

    public GuardianService(GuardianRepository guardians, StudentGuardianRepository links, StudentRepository students,
            InvitationRepository invitations, InvitationService invitationService, AuditService audit) {
        this.guardians = guardians;
        this.links = links;
        this.students = students;
        this.invitations = invitations;
        this.invitationService = invitationService;
        this.audit = audit;
    }

    public PageResponse<GuardianResponse> list(CurrentUser user, String query, ProfileStatus status, int page,
            int size) {
        Specification<Guardian> filter = (g, q, cb) -> cb.equal(g.get("orgId"), user.orgId());
        if (status != null) {
            filter = filter.and((g, q, cb) -> cb.equal(g.get("status"), status));
        }
        if (query != null && !query.isBlank()) {
            filter = filter.and((g, q, cb) ->
                    cb.like(g.get("searchText"), SearchText.containsPattern(query), SearchText.ESCAPE));
        }
        Page<Guardian> found = guardians.findAll(filter, PageResponse.request(page, size, Sort.by("fullName", "id")));
        Map<UUID, GuardianResponse> responses = describe(user.orgId(), found.getContent());
        return PageResponse.of(found, g -> responses.get(g.getId()));
    }

    public List<LinkedGuardian> linkedTo(UUID orgId, UUID studentId) {
        List<StudentGuardian> found = links.findByOrgIdAndStudentIdAndActiveMarkerTrueOrderByCreatedAt(orgId, studentId);
        Map<UUID, GuardianResponse> responses =
                describe(orgId, found.stream().map(StudentGuardian::getGuardian).toList());
        return found.stream()
                .map(l -> new LinkedGuardian(l.getRelationship(), responses.get(l.getGuardian().getId()))).toList();
    }

    @Transactional
    public GuardianResponse create(CurrentUser user, GuardianProfile profile) {
        return describe(user.orgId(), save(user, profile));
    }

    @Transactional
    public GuardianResponse update(CurrentUser user, UUID id, UpdateGuardianRequest request) {
        Guardian guardian = lock(user.orgId(), id);
        Map<String, ?> before = snapshot(guardian);
        if (request.profile() != null) {
            Contact contact = contact(user.orgId(), request.profile(), id);
            if (!Objects.equals(contact.email(), guardian.getEmail())) {
                if (guardian.getUserId() != null) {
                    throw ApiException.conflict("GUARDIAN_EMAIL_LOCKED", "The email is the login of a linked account");
                }
                // Otherwise the old address could still open this family's data.
                invitationService.revokeForGuardian(user.orgId(), id);
            }
            guardian.setProfile(request.profile().fullName().strip(), contact.email(), contact.phone());
        }
        if (request.status() == ProfileStatus.ARCHIVED && guardian.getStatus() == ProfileStatus.ACTIVE) {
            if (links.existsByOrgIdAndGuardianIdAndActiveMarkerTrue(user.orgId(), id)) {
                throw ApiException.conflict("GUARDIAN_STILL_LINKED", "Unlink every student first");
            }
            invitationService.revokeForGuardian(user.orgId(), id);
        }
        if (request.status() != null) {
            guardian.setStatus(request.status());
        }
        Map<String, ?> after = snapshot(guardian);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "GUARDIAN_UPDATED", "guardian", id, before, after);
        }
        return describe(user.orgId(), guardian);
    }

    @Transactional
    public LinkedGuardian link(CurrentUser user, UUID studentId, LinkGuardianRequest request) {
        if ((request.guardianId() == null) == (request.profile() == null)) {
            throw ApiException.badRequest("GUARDIAN_CHOICE_REQUIRED", "Send either guardianId or profile");
        }
        Student student = students.findForUpdateByIdAndOrgId(studentId, user.orgId())
                .orElseThrow(() -> new NotFoundException("Student not found"));
        Guardian guardian = request.guardianId() == null
                ? save(user, request.profile()) : lock(user.orgId(), request.guardianId());
        if (student.getStatus() != ProfileStatus.ACTIVE || guardian.getStatus() != ProfileStatus.ACTIVE) {
            throw ApiException.conflict("PROFILE_ARCHIVED", "Restore the profile first");
        }
        if (links.findByOrgIdAndStudentIdAndGuardianIdAndActiveMarkerTrue(user.orgId(), studentId, guardian.getId())
                .isPresent()) {
            throw ApiException.conflict("GUARDIAN_ALREADY_LINKED", "This guardian is already linked to the student");
        }
        StudentGuardian link = links.save(new StudentGuardian(student, guardian, request.relationship()));
        audit.record(user, user.orgId(), "GUARDIAN_LINKED", "student_guardian", link.getId(), null,
                Map.of("studentId", studentId, "guardianId", guardian.getId(), "relationship", link.getRelationship()));
        return new LinkedGuardian(link.getRelationship(), describe(user.orgId(), guardian));
    }

    @Transactional
    public void unlink(CurrentUser user, UUID studentId, UUID guardianId) {
        StudentGuardian link = links
                .findByOrgIdAndStudentIdAndGuardianIdAndActiveMarkerTrue(user.orgId(), studentId, guardianId)
                .orElseThrow(() -> new NotFoundException("Link not found"));
        link.end();
        audit.record(user, user.orgId(), "GUARDIAN_UNLINKED", "student_guardian", link.getId(),
                Map.of("studentId", studentId, "guardianId", guardianId), null);
    }

    private Guardian save(CurrentUser user, GuardianProfile profile) {
        Contact contact = contact(user.orgId(), profile, null);
        Guardian created = guardians.save(
                new Guardian(user.orgId(), profile.fullName().strip(), contact.email(), contact.phone()));
        audit.record(user, user.orgId(), "GUARDIAN_CREATED", "guardian", created.getId(), null, snapshot(created));
        return created;
    }

    private Guardian lock(UUID orgId, UUID id) {
        return guardians.findForUpdateByIdAndOrgId(id, orgId)
                .orElseThrow(() -> new NotFoundException("Guardian not found"));
    }

    private Contact contact(UUID orgId, GuardianProfile profile, UUID ownId) {
        String email = profile.email() == null || profile.email().isBlank()
                ? null : profile.email().strip().toLowerCase(Locale.ROOT);
        String phone = profile.phone() == null ? null : profile.phone().replaceAll("[ .-]", "");
        if (email == null && phone == null) {
            throw ApiException.badRequest("GUARDIAN_CONTACT_REQUIRED", "Enter an email address or a phone number");
        }
        if (email != null) {
            guardians.findByOrgIdAndEmail(orgId, email).filter(g -> !g.getId().equals(ownId)).ifPresent(g -> {
                throw ApiException.conflict("GUARDIAN_EMAIL_TAKEN", "Another guardian already has this email");
            });
        }
        return new Contact(email, phone);
    }

    private GuardianResponse describe(UUID orgId, Guardian guardian) {
        return describe(orgId, List.of(guardian)).get(guardian.getId());
    }

    private Map<UUID, GuardianResponse> describe(UUID orgId, List<Guardian> found) {
        List<UUID> ids = found.stream().map(Guardian::getId).toList();
        Map<UUID, List<StudentRef>> children = links
                .findByOrgIdAndGuardianIdInAndActiveMarkerTrueOrderByCreatedAt(orgId, ids).stream()
                .collect(Collectors.groupingBy(l -> l.getGuardian().getId(),
                        Collectors.mapping(l -> StudentRef.of(l.getStudent()), Collectors.toList())));
        Instant now = Instant.now();
        Set<UUID> invited = invitations
                .findByOrganizationIdAndGuardianIdInAndAcceptedAtIsNullAndRevokedAtIsNull(orgId, ids).stream()
                .filter(i -> i.isPending(now)).map(Invitation::getGuardianId).collect(Collectors.toSet());
        return found.stream().collect(Collectors.toMap(Guardian::getId, g -> GuardianResponse.of(g,
                g.getUserId() != null ? AccountStatus.ACTIVE
                        : invited.contains(g.getId()) ? AccountStatus.INVITED : AccountStatus.NONE,
                children.getOrDefault(g.getId(), List.of())), (first, same) -> first));
    }

    private static Map<String, ?> snapshot(Guardian g) {
        return Map.of("fullName", g.getFullName(), "email", String.valueOf(g.getEmail()),
                "phone", String.valueOf(g.getPhone()), "status", g.getStatus());
    }

    private record Contact(String email, String phone) {
    }
}
