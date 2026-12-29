package com.tutorhub.registration.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.email.EmailMessage;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.registration.dto.RegistrationDtos.DecideRequest;
import com.tutorhub.registration.dto.RegistrationDtos.Decision;
import com.tutorhub.registration.dto.RegistrationDtos.RegistrationResponse;
import com.tutorhub.registration.dto.RegistrationDtos.StudentMatch;
import com.tutorhub.registration.entity.RegistrationRequest;
import com.tutorhub.registration.entity.RegistrationStatus;
import com.tutorhub.registration.repository.RegistrationRequestRepository;
import com.tutorhub.student.dto.GuardianDtos.GuardianProfile;
import com.tutorhub.student.dto.GuardianDtos.LinkGuardianRequest;
import com.tutorhub.student.dto.StudentDtos.StudentProfile;
import com.tutorhub.student.entity.Guardian;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.entity.StudentGuardian;
import com.tutorhub.student.repository.GuardianRepository;
import com.tutorhub.student.repository.StudentGuardianRepository;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.student.service.GuardianService;
import com.tutorhub.student.service.StudentService;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollmentResponse;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.studyclass.service.EnrollmentService;
import jakarta.persistence.criteria.Predicate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The owner's side of admissions: approving creates the student, the guardian link and the enrollment together. */
@Service
@Transactional(readOnly = true)
public class RegistrationService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegistrationRequestRepository registrations;
    private final OrganizationRepository organizations;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    private final StudentRepository students;
    private final GuardianRepository guardians;
    private final StudentGuardianRepository links;
    private final ClassService classService;
    private final EnrollmentService enrollmentService;
    private final StudentService studentService;
    private final GuardianService guardianService;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public RegistrationService(RegistrationRequestRepository registrations, OrganizationRepository organizations,
            StudyClassRepository classes, EnrollmentRepository enrollments, StudentRepository students,
            GuardianRepository guardians, StudentGuardianRepository links, ClassService classService,
            EnrollmentService enrollmentService, StudentService studentService, GuardianService guardianService,
            AuditService audit, ApplicationEventPublisher events) {
        this.registrations = registrations;
        this.organizations = organizations;
        this.classes = classes;
        this.enrollments = enrollments;
        this.students = students;
        this.guardians = guardians;
        this.links = links;
        this.classService = classService;
        this.enrollmentService = enrollmentService;
        this.studentService = studentService;
        this.guardianService = guardianService;
        this.audit = audit;
        this.events = events;
    }

    /** Open requests oldest first, decided ones newest first. */
    public PageResponse<RegistrationResponse> list(CurrentUser user, RegistrationStatus status, int page, int size) {
        if (status == RegistrationStatus.UNVERIFIED) {
            throw ApiException.badRequest("INVALID_STATUS", "Unverified requests are not listed");
        }
        Sort sort = isOpen(status) ? Sort.by("contactVerifiedAt", "id")
                : Sort.by(Sort.Direction.DESC, "decidedAt", "id");
        Page<RegistrationRequest> found =
                registrations.findByOrgIdAndStatus(user.orgId(), status, PageResponse.request(page, size, sort));
        Map<UUID, RegistrationResponse> responses = describe(user.orgId(), found.getContent());
        return PageResponse.of(found, r -> responses.get(r.getId()));
    }

    /** Locks organization, class and request in this order, like every other operation. */
    @Transactional
    public RegistrationResponse decide(CurrentUser user, UUID id, DecideRequest request) {
        Organization org = organizations.findForUpdateById(user.orgId()).orElseThrow(RegistrationService::notFound);
        UUID classId = registrations.findClassId(id, user.orgId()).orElseThrow(RegistrationService::notFound);
        StudyClass studyClass = classes.findForUpdateByIdAndOrgId(classId, user.orgId())
                .orElseThrow(RegistrationService::notFound);
        RegistrationRequest registration = registrations.findForUpdateByIdAndOrgId(id, user.orgId())
                .filter(r -> r.getStatus() != RegistrationStatus.UNVERIFIED)
                .orElseThrow(RegistrationService::notFound);
        RegistrationStatus before = registration.getStatus();
        if (!isOpen(before) || before == RegistrationStatus.WAITLISTED && request.decision() == Decision.WAITLIST) {
            throw ApiException.conflict("REGISTRATION_DECIDED", "This request was already handled");
        }
        String note = request.note() == null || request.note().isBlank() ? null : request.note().strip();
        String result = switch (request.decision()) {
            case APPROVE -> {
                UUID studentId = request.studentId() == null
                        ? createStudent(user, registration, Boolean.TRUE.equals(request.confirmNew())) : request.studentId();
                EnrollmentResponse created = enrollmentService.enroll(user, classId,
                        new EnrollRequest(studentId, request.startDate()));
                registration.approve(enrollments.getReferenceById(created.id()), user.userId(), note);
                yield "đã được chấp nhận. Ngày vào học: " + created.startDate().format(DATE);
            }
            case WAITLIST -> {
                registration.waitlist(user.userId(), note);
                yield "đã được đưa vào danh sách chờ. Đơn vị sẽ báo khi có chỗ";
            }
            case REJECT -> {
                registration.reject(user.userId(), note);
                yield "chưa được chấp nhận";
            }
        };
        audit.record(user, user.orgId(), "REGISTRATION_" + registration.getStatus(), "registration_request", id,
                Map.of("status", before), Map.of("status", registration.getStatus(), "classId", classId));
        sendResult(org, studyClass, registration.getContactEmail(), result, note);
        return describe(user.orgId(), List.of(registration)).get(id);
    }

    private UUID createStudent(CurrentUser user, RegistrationRequest r, boolean confirmNew) {
        if (!confirmNew && !sameName(user.orgId(), List.of(r)).isEmpty()) {
            throw ApiException.conflict("STUDENT_MATCH_FOUND", "Choose an existing student or confirm a new one");
        }
        UUID studentId = studentService.create(user,
                new StudentProfile(r.getStudentName(), null, r.getDateOfBirth())).id();
        // The emailed link proved who owns the address, so an existing guardian with it is the same person.
        Optional<Guardian> known = guardians.findByOrgIdAndEmail(user.orgId(), r.getContactEmail());
        guardianService.link(user, studentId, new LinkGuardianRequest(known.map(Guardian::getId).orElse(null),
                known.isPresent() ? null
                        : new GuardianProfile(r.getGuardianName(), r.getContactEmail(), r.getContactPhone()),
                r.getRelationship()));
        return studentId;
    }

    private Map<UUID, RegistrationResponse> describe(UUID orgId, List<RegistrationRequest> found) {
        Map<UUID, Long> sizes = classService.sizes(orgId);
        List<RegistrationRequest> open = found.stream().filter(r -> isOpen(r.getStatus())).toList();
        List<Student> matches = sameName(orgId, open);
        List<UUID> ids = matches.stream().map(Student::getId).toList();
        Map<UUID, Set<UUID>> classesOf = enrollments
                .findByOrgIdAndStudentIdInAndActiveMarkerTrueOrderByStartDate(orgId, ids).stream()
                .collect(Collectors.groupingBy(e -> e.getStudent().getId(),
                        Collectors.mapping((Enrollment e) -> e.getStudyClass().getId(), Collectors.toSet())));
        Map<UUID, List<StudentGuardian>> linksOf = links.findByOrgIdAndStudentIdInAndActiveMarkerTrue(orgId, ids)
                .stream().collect(Collectors.groupingBy(l -> l.getStudent().getId()));
        return found.stream().collect(Collectors.toMap(RegistrationRequest::getId, r -> {
            StudyClass c = r.getStudyClass();
            List<StudentMatch> same = isOpen(r.getStatus()) ? matches.stream()
                    .filter(s -> SearchText.normalize(s.getFullName()).equals(r.getStudentKey()))
                    .map(s -> new StudentMatch(s.getId(), s.getCode(), s.getFullName(), s.getDateOfBirth(),
                            s.getStatus(),
                            linksOf.getOrDefault(s.getId(), List.of()).stream()
                                    .anyMatch(l -> r.getContactEmail().equals(l.getGuardian().getEmail())),
                            classesOf.getOrDefault(s.getId(), Set.of()).contains(c.getId())))
                    .toList() : List.of();
            return RegistrationResponse.of(r, Math.max(0, c.getCapacity() - sizes.getOrDefault(c.getId(), 0L)), same);
        }));
    }

    /** Students whose whole name equals the name in one of the requests, ignoring case and accents. */
    private List<Student> sameName(UUID orgId, Collection<RegistrationRequest> requests) {
        Set<String> names = requests.stream().map(RegistrationRequest::getStudentKey).collect(Collectors.toSet());
        if (names.isEmpty()) {
            return List.of();
        }
        return students.findAll((s, q, cb) -> cb.and(cb.equal(s.get("orgId"), orgId), cb.or(names.stream()
                        .map(n -> cb.like(s.get("searchText"), SearchText.firstWordsPattern(n), SearchText.ESCAPE))
                        .toArray(Predicate[]::new))), Sort.by("code")).stream()
                .filter(s -> names.contains(SearchText.normalize(s.getFullName()))).toList();
    }

    private void sendResult(Organization org, StudyClass studyClass, String email, String result, String note) {
        events.publishEvent(new EmailMessage(email, "TutorHub - Kết quả đăng ký học", """
                Đăng ký lớp "%s" tại "%s" %s.%s"""
                .formatted(studyClass.getName(), org.getName(), result,
                        note == null ? "" : "\n\nLời nhắn từ đơn vị:\n" + note)));
    }

    private static boolean isOpen(RegistrationStatus status) {
        return status == RegistrationStatus.PENDING || status == RegistrationStatus.WAITLISTED;
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Registration not found");
    }
}
