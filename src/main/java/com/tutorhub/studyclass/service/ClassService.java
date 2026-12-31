package com.tutorhub.studyclass.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.studyclass.dto.ClassDtos.Admissions;
import com.tutorhub.studyclass.dto.ClassDtos.AssignedTeacher;
import com.tutorhub.studyclass.dto.ClassDtos.ClassDetails;
import com.tutorhub.studyclass.dto.ClassDtos.ClassResponse;
import com.tutorhub.studyclass.dto.ClassDtos.CreateClassRequest;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateClassRequest;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.ClassTeacher;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.ClassTeacherRepository;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Classes and teacher assignments. A teacher reads only the classes assigned to them. */
@Service
@Transactional(readOnly = true)
public class ClassService {

    private final StudyClassRepository classes;
    private final ClassTeacherRepository classTeachers;
    private final EnrollmentRepository enrollments;
    private final MembershipRepository memberships;
    private final OrganizationService organizations;
    private final PlanService plans;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public ClassService(StudyClassRepository classes, ClassTeacherRepository classTeachers,
            EnrollmentRepository enrollments, MembershipRepository memberships, OrganizationService organizations,
            PlanService plans, AuditService audit, ApplicationEventPublisher events) {
        this.classes = classes;
        this.classTeachers = classTeachers;
        this.enrollments = enrollments;
        this.memberships = memberships;
        this.organizations = organizations;
        this.plans = plans;
        this.audit = audit;
        this.events = events;
    }

    public List<ClassResponse> list(CurrentUser user) {
        List<StudyClass> found = classes.findByOrgIdOrderByName(user.orgId());
        if (user.role() == Role.TEACHER) {
            Set<UUID> visible = classTeachers.findVisibleClassIds(user.orgId(), user.membershipId());
            found = found.stream().filter(c -> visible.contains(c.getId())).toList();
        }
        Map<UUID, Long> sizes = sizes(user.orgId());
        Map<UUID, List<AssignedTeacher>> teachers = classTeachers
                .findByOrgIdAndStudyClassIdInAndActiveMarkerTrueOrderByCreatedAt(user.orgId(),
                        found.stream().map(StudyClass::getId).toList()).stream()
                .collect(Collectors.groupingBy(t -> t.getStudyClass().getId(),
                        Collectors.mapping(AssignedTeacher::of, Collectors.toList())));
        return found.stream().map(c -> ClassResponse.of(c, sizes.getOrDefault(c.getId(), 0L),
                teachers.getOrDefault(c.getId(), List.of()))).toList();
    }

    public ClassResponse get(CurrentUser user, UUID id) {
        return describe(requireVisible(user, id));
    }

    /** Current students per class; classes without any are missing. */
    public Map<UUID, Long> sizes(UUID orgId) {
        return enrollments.countActiveByClass(orgId).stream().collect(Collectors.toMap(
                EnrollmentRepository.ClassSize::getClassId, EnrollmentRepository.ClassSize::getStudents));
    }

    /** The class if the caller may open it; otherwise 404, so nobody learns that it exists. */
    public StudyClass requireVisible(CurrentUser user, UUID id) {
        return classes.findByIdAndOrgId(id, user.orgId()).filter(c -> visibleIds(user).contains(id))
                .orElseThrow(ClassService::notFound);
    }

    /** Classes the caller works with: all of them for the owner, the assigned ones for a teacher. */
    public Set<UUID> visibleIds(CurrentUser user) {
        return switch (user.role()) {
            case OWNER -> classes.findIds(user.orgId());
            case TEACHER -> classTeachers.findVisibleClassIds(user.orgId(), user.membershipId());
            default -> Set.of();
        };
    }

    /** Locks the class before checking access, so the returned status stays true until the transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StudyClass lockVisible(CurrentUser user, UUID id) {
        lock(user.orgId(), id);
        return requireVisible(user, id);
    }

    @Transactional
    public ClassResponse create(CurrentUser user, CreateClassRequest request) {
        ClassStatus status = request.status() == null ? ClassStatus.ACTIVE : request.status();
        if (status == ClassStatus.CLOSED) {
            throw ApiException.badRequest("INVALID_CLASS_STATUS", "A new class cannot be closed");
        }
        plans.requireClassSlot(user.orgId(),
                () -> classes.countByOrgIdAndStatusNot(user.orgId(), ClassStatus.CLOSED));
        ClassDetails details = request.details();
        StudyClass created = classes.save(new StudyClass(user.orgId(), details.name().strip(),
                details.subject().strip(), details.capacity(), status));
        audit.record(user, user.orgId(), "CLASS_CREATED", "class", created.getId(), null, snapshot(created));
        return describe(created);
    }

    @Transactional
    public ClassResponse update(CurrentUser user, UUID id, UpdateClassRequest request) {
        if (request.status() != null && request.status() != ClassStatus.CLOSED) {
            // Only reopening needs a slot. The organization is always locked before the class.
            plans.requireClassSlot(user.orgId(),
                    () -> classes.existsByIdAndOrgIdAndStatus(id, user.orgId(), ClassStatus.CLOSED)
                            ? classes.countByOrgIdAndStatusNot(user.orgId(), ClassStatus.CLOSED) : 0);
        }
        StudyClass studyClass = lock(user.orgId(), id);
        Map<String, ?> before = snapshot(studyClass);
        if (request.details() != null) {
            ClassDetails details = request.details();
            if (details.capacity() < studyClass.getCapacity() && details.capacity()
                    < enrollments.countByOrgIdAndStudyClassIdAndActiveMarkerTrue(user.orgId(), id)) {
                throw ApiException.conflict("CAPACITY_TOO_LOW", "More students are enrolled than the new capacity");
            }
            studyClass.setDetails(details.name().strip(), details.subject().strip(), details.capacity());
        }
        if (request.status() != null) {
            boolean closing = request.status() == ClassStatus.CLOSED && studyClass.getStatus() != ClassStatus.CLOSED;
            studyClass.setStatus(request.status());
            if (closing) {
                events.publishEvent(new ClassClosed(user, studyClass));
            }
        }
        if (request.admissions() != null) {
            Admissions admissions = request.admissions();
            if (admissions.open() && studyClass.getStatus() != ClassStatus.ACTIVE) {
                throw ApiException.conflict("CLASS_NOT_ACTIVE", "Open the class before taking registrations");
            }
            studyClass.setEnrollment(admissions.open(), admissions.info() == null || admissions.info().isBlank()
                    ? null : admissions.info().strip());
        }
        Map<String, ?> after = snapshot(studyClass);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "CLASS_UPDATED", "class", id, before, after);
        }
        return describe(studyClass);
    }

    @Transactional
    public ClassResponse assignTeacher(CurrentUser user, UUID classId, UUID teacherId) {
        requireTeacherFeature(user);
        StudyClass studyClass = lock(user.orgId(), classId);
        Membership teacher = memberships.findByIdAndOrganizationIdAndRoleIn(teacherId, user.orgId(),
                Set.of(Role.TEACHER, Role.OWNER)).orElseThrow(() -> new NotFoundException("Teacher not found"));
        if (teacher.getStatus() != AccessStatus.ACTIVE) {
            throw ApiException.conflict("TEACHER_LOCKED", "Unlock the teacher first");
        }
        if (findAssignment(user.orgId(), classId, teacherId).isPresent()) {
            throw ApiException.conflict("TEACHER_ALREADY_ASSIGNED", "This teacher already teaches the class");
        }
        ClassTeacher created = classTeachers.save(new ClassTeacher(studyClass, teacher, BusinessTime.today()));
        audit.record(user, user.orgId(), "TEACHER_ASSIGNED", "class_teacher", created.getId(), null,
                Map.of("classId", classId, "teacherId", teacherId));
        return describe(studyClass);
    }

    @Transactional
    public void unassignTeacher(CurrentUser user, UUID classId, UUID teacherId) {
        requireTeacherFeature(user);
        lock(user.orgId(), classId);
        ClassTeacher current = findAssignment(user.orgId(), classId, teacherId)
                .orElseThrow(() -> new NotFoundException("Assignment not found"));
        current.end(BusinessTime.today());
        audit.record(user, user.orgId(), "TEACHER_UNASSIGNED", "class_teacher", current.getId(),
                Map.of("classId", classId, "teacherId", teacherId), null);
    }

    private Optional<ClassTeacher> findAssignment(UUID orgId, UUID classId, UUID teacherId) {
        return classTeachers.findByOrgIdAndStudyClassIdAndMembershipIdAndActiveMarkerTrue(orgId, classId, teacherId);
    }

    private void requireTeacherFeature(CurrentUser user) {
        plans.requireCenterFeature(organizations.getEntity(user.orgId()), Feature.MULTI_TEACHER);
    }

    private StudyClass lock(UUID orgId, UUID id) {
        return classes.findForUpdateByIdAndOrgId(id, orgId).orElseThrow(ClassService::notFound);
    }

    private ClassResponse describe(StudyClass c) {
        return ClassResponse.of(c, enrollments.countByOrgIdAndStudyClassIdAndActiveMarkerTrue(c.getOrgId(), c.getId()),
                classTeachers.findByOrgIdAndStudyClassIdInAndActiveMarkerTrueOrderByCreatedAt(c.getOrgId(),
                        List.of(c.getId())).stream().map(AssignedTeacher::of).toList());
    }

    private static Map<String, ?> snapshot(StudyClass c) {
        return Map.of("name", c.getName(), "subject", c.getSubject(), "capacity", c.getCapacity(),
                "status", c.getStatus(), "admissionsOpen", c.isEnrollmentOpen(),
                "admissionsInfo", String.valueOf(c.getEnrollmentInfo()));
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Class not found");
    }
}
