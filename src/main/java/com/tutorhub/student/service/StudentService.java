package com.tutorhub.student.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.service.InvitationService;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.student.dto.StudentDtos.ClassRef;
import com.tutorhub.student.dto.StudentDtos.StudentDetail;
import com.tutorhub.student.dto.StudentDtos.StudentEnrollment;
import com.tutorhub.student.dto.StudentDtos.StudentProfile;
import com.tutorhub.student.dto.StudentDtos.StudentResponse;
import com.tutorhub.student.dto.StudentDtos.UpdateStudentRequest;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Student profiles. Reads are limited by {@link StudentAccess}; only the owner can change anything. */
@Service
@Transactional(readOnly = true)
public class StudentService {

    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final StudentAccess access;
    private final GuardianService guardians;
    private final StudentAccountService accounts;
    private final InvitationService invitations;
    private final PlanService plans;
    private final AuditService audit;

    public StudentService(StudentRepository students, EnrollmentRepository enrollments, StudentAccess access,
            GuardianService guardians, StudentAccountService accounts, InvitationService invitations,
            PlanService plans, AuditService audit) {
        this.students = students;
        this.enrollments = enrollments;
        this.access = access;
        this.guardians = guardians;
        this.accounts = accounts;
        this.invitations = invitations;
        this.plans = plans;
        this.audit = audit;
    }

    public PageResponse<StudentResponse> list(CurrentUser user, String query, ProfileStatus status, int page,
            int size) {
        StudentAccess.Scope scope = access.of(user);
        Specification<Student> filter = scope.students();
        if (status != null) {
            filter = filter.and((s, q, cb) -> cb.equal(s.get("status"), status));
        }
        if (query != null && !query.isBlank()) {
            filter = filter.and((s, q, cb) ->
                    cb.like(s.get("searchText"), SearchText.containsPattern(query), SearchText.ESCAPE));
        }
        Page<Student> found = students.findAll(filter, PageResponse.request(page, size, Sort.by("fullName", "id")));
        Map<UUID, List<ClassRef>> classes = enrollments.findByOrgIdAndStudentIdInAndActiveMarkerTrueOrderByStartDate(
                        user.orgId(), found.map(Student::getId).getContent()).stream()
                .filter(scope.enrollments())
                .collect(Collectors.groupingBy(e -> e.getStudent().getId(), Collectors.mapping(
                        e -> new ClassRef(e.getStudyClass().getId(), e.getStudyClass().getName()),
                        Collectors.toList())));
        return PageResponse.of(found, s -> StudentResponse.of(s, classes.getOrDefault(s.getId(), List.of())));
    }

    public StudentDetail get(CurrentUser user, UUID id) {
        StudentAccess.Scope scope = access.of(user);
        Student student = students.findOne(scope.students().and((s, q, cb) -> cb.equal(s.get("id"), id)))
                .orElseThrow(StudentService::notFound);
        List<StudentEnrollment> history = enrollments
                .findByOrgIdAndStudentIdOrderByStartDateDescCreatedAtDesc(user.orgId(), id).stream()
                .filter(scope.enrollments()).map(StudentEnrollment::of).toList();
        boolean owner = user.role() == Role.OWNER;
        return new StudentDetail(student.getId(), student.getCode(), student.getFullName(), student.getDateOfBirth(),
                student.getStatus(), history, owner ? accounts.accountOf(student) : null,
                owner ? guardians.linkedTo(user.orgId(), id) : null);
    }

    @Transactional
    public StudentDetail create(CurrentUser user, StudentProfile profile) {
        // Also serializes code generation, because the organization stays locked until commit.
        plans.requireStudentSlot(user.orgId(),
                () -> students.countByOrgIdAndStatus(user.orgId(), ProfileStatus.ACTIVE));
        String code = profile.code() == null ? nextCode(user.orgId()) : freeCode(user.orgId(), profile.code(), null);
        Student student = students.save(
                new Student(user.orgId(), code, profile.fullName().strip(), profile.dateOfBirth()));
        audit.record(user, user.orgId(), "STUDENT_CREATED", "student", student.getId(), null, snapshot(student));
        return get(user, student.getId());
    }

    @Transactional
    public StudentDetail update(CurrentUser user, UUID id, UpdateStudentRequest request) {
        if (request.status() == ProfileStatus.ACTIVE) {
            // Locked before the student, in the same order as every other operation.
            restoreSlot(user.orgId(), id);
        }
        Student student = students.findForUpdateByIdAndOrgId(id, user.orgId())
                .orElseThrow(StudentService::notFound);
        Map<String, ?> before = snapshot(student);
        if (request.profile() != null) {
            StudentProfile profile = request.profile();
            String code = profile.code() == null ? student.getCode() : freeCode(user.orgId(), profile.code(), id);
            student.setProfile(code, profile.fullName().strip(), profile.dateOfBirth());
        }
        if (request.status() == ProfileStatus.ARCHIVED && student.getStatus() == ProfileStatus.ACTIVE) {
            if (enrollments.existsByOrgIdAndStudentIdAndActiveMarkerTrue(user.orgId(), id)) {
                throw ApiException.conflict("STUDENT_STILL_ENROLLED", "Withdraw the student from every class first");
            }
            invitations.revokeForStudent(user.orgId(), id);
        }
        if (request.status() != null) {
            student.setStatus(request.status());
        }
        Map<String, ?> after = snapshot(student);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "STUDENT_UPDATED", "student", id, before, after);
        }
        return get(user, id);
    }

    /** An active student already has a slot, so restoring must only be checked for archived ones. */
    private void restoreSlot(UUID orgId, UUID id) {
        plans.requireStudentSlot(orgId, () -> students.existsByIdAndOrgIdAndStatus(id, orgId, ProfileStatus.ARCHIVED)
                ? students.countByOrgIdAndStatus(orgId, ProfileStatus.ACTIVE) : 0);
    }

    private String freeCode(UUID orgId, String raw, UUID ownId) {
        String code = raw.toUpperCase(Locale.ROOT);
        students.findByOrgIdAndCode(orgId, code).filter(s -> !s.getId().equals(ownId)).ifPresent(s -> {
            throw ApiException.conflict("STUDENT_CODE_TAKEN", "Another student already has this code");
        });
        return code;
    }

    private String nextCode(UUID orgId) {
        long number = students.countByOrgId(orgId) + 1;
        while (students.findByOrgIdAndCode(orgId, "HS%04d".formatted(number)).isPresent()) {
            number++;
        }
        return "HS%04d".formatted(number);
    }

    private static Map<String, ?> snapshot(Student s) {
        return Map.of("code", s.getCode(), "fullName", s.getFullName(),
                "dateOfBirth", String.valueOf(s.getDateOfBirth()), "status", s.getStatus());
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Student not found");
    }
}
