package com.tutorhub.studyclass.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.common.validation.VndThousands;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.studyclass.dto.ClassDtos.DiscountRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollmentResponse;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateEnrollmentRequest;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.EnrollmentStatus;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts students in classes and takes them out. Every change locks the class first, so simultaneous requests
 * cannot exceed the capacity, and rows are only ended, never deleted.
 */
@Service
@Transactional(readOnly = true)
public class EnrollmentService {

    /** Catches mistyped years while still allowing classes that started long ago to be entered. */
    private static final int MAX_YEARS_BACK = 10;
    private static final int MAX_YEARS_AHEAD = 1;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final EnrollmentRepository enrollments;
    private final StudyClassRepository classes;
    private final StudentRepository students;
    private final ClassService classService;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public EnrollmentService(EnrollmentRepository enrollments, StudyClassRepository classes,
            StudentRepository students, ClassService classService, AuditService audit,
            ApplicationEventPublisher events) {
        this.enrollments = enrollments;
        this.classes = classes;
        this.students = students;
        this.classService = classService;
        this.audit = audit;
        this.events = events;
    }

    /** Current and past students of a class, oldest first. */
    public List<EnrollmentResponse> list(CurrentUser user, UUID classId) {
        classService.requireVisible(user, classId);
        return enrollments.findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(user.orgId(), classId).stream()
                .map(e -> EnrollmentResponse.of(e, user.role() == Role.OWNER)).toList();
    }

    @Transactional
    public EnrollmentResponse enroll(CurrentUser user, UUID classId, EnrollRequest request) {
        StudyClass studyClass = lockClass(user.orgId(), classId);
        Student student = students.findForUpdateByIdAndOrgId(request.studentId(), user.orgId())
                .orElseThrow(() -> new NotFoundException("Student not found"));
        if (studyClass.getStatus() == ClassStatus.CLOSED) {
            throw ApiException.conflict("CLASS_CLOSED", "The class is closed");
        }
        if (student.getStatus() != ProfileStatus.ACTIVE) {
            throw ApiException.conflict("PROFILE_ARCHIVED", "Restore the profile first");
        }
        LocalDate startDate = request.startDate() == null ? BusinessTime.today() : request.startDate();
        List<Enrollment> periods =
                enrollments.findByOrgIdAndStudyClassIdAndStudentId(user.orgId(), classId, student.getId());
        if (periods.stream().anyMatch(e -> e.getStatus() == EnrollmentStatus.ACTIVE)) {
            throw ApiException.conflict("ALREADY_ENROLLED", "The student is already in this class");
        }
        requireValidStart(startDate, periods);
        if (enrollments.countByOrgIdAndStudyClassIdAndActiveMarkerTrue(user.orgId(), classId)
                >= studyClass.getCapacity()) {
            throw ApiException.conflict("CLASS_FULL", "The class has no free place");
        }
        Enrollment created = enrollments.save(new Enrollment(studyClass, student, startDate));
        audit.record(user, user.orgId(), "STUDENT_ENROLLED", "enrollment", created.getId(), null, snapshot(created));
        return EnrollmentResponse.of(created, true);
    }

    @Transactional
    public EnrollmentResponse update(CurrentUser user, UUID classId, UUID id, UpdateEnrollmentRequest request) {
        lockClass(user.orgId(), classId);
        Enrollment enrollment = enrollments.findByIdAndOrgIdAndStudyClassId(id, user.orgId(), classId)
                .orElseThrow(() -> new NotFoundException("Enrollment not found"));
        boolean withdraw = request.status() == EnrollmentStatus.WITHDRAWN;
        if (Stream.of(request.startDate(), request.status(), request.discount()).filter(Objects::nonNull).count() != 1
                || !withdraw && (request.status() != null || request.endDate() != null)) {
            throw ApiException.badRequest("INVALID_ENROLLMENT_CHANGE",
                    "Send either startDate, status WITHDRAWN or discount");
        }
        if (request.discount() != null) {
            return setDiscount(user, enrollment, request.discount());
        }
        if (enrollment.getStatus() != EnrollmentStatus.ACTIVE) {
            throw ApiException.conflict("ALREADY_WITHDRAWN", "The student has already left; enroll again instead");
        }
        Map<String, ?> before = snapshot(enrollment);
        if (withdraw) {
            enrollment.withdraw(lastDay(enrollment, request.endDate()));
        } else {
            requireValidStart(request.startDate(), enrollments.findByOrgIdAndStudyClassIdAndStudentId(
                    user.orgId(), classId, enrollment.getStudent().getId()));
            enrollment.setStartDate(request.startDate());
        }
        events.publishEvent(new EnrollmentPeriodChanged(enrollment));
        audit.record(user, user.orgId(), withdraw ? "STUDENT_WITHDRAWN" : "ENROLLMENT_START_CHANGED", "enrollment",
                id, before, snapshot(enrollment));
        return EnrollmentResponse.of(enrollment, true);
    }

    private EnrollmentResponse setDiscount(CurrentUser user, Enrollment enrollment, DiscountRequest request) {
        BigDecimal value = request.value();
        boolean valid = switch (request.type()) {
            case NONE -> value == null;
            case PERCENT -> value != null && value.stripTrailingZeros().scale() <= 0 && value.signum() > 0
                    && value.compareTo(HUNDRED) <= 0;
            case AMOUNT -> value != null && VndThousands.Validator.isValid(value);
        };
        if (!valid) {
            throw ApiException.badRequest("INVALID_DISCOUNT",
                    "The discount must be 1 to 100 percent or a whole number of thousands");
        }
        Map<String, ?> before = snapshot(enrollment);
        enrollment.setDiscount(value == null ? Discount.NONE : new Discount(request.type(), value.setScale(0)));
        Map<String, ?> after = snapshot(enrollment);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "DISCOUNT_CHANGED", "enrollment", enrollment.getId(), before, after);
        }
        return EnrollmentResponse.of(enrollment, true);
    }

    private static LocalDate lastDay(Enrollment enrollment, LocalDate requested) {
        LocalDate today = BusinessTime.today();
        if (requested == null) {
            // Someone who has not started yet leaves without a single day in the class.
            return enrollment.getStartDate().isAfter(today) ? enrollment.getStartDate().minusDays(1) : today;
        }
        if (requested.isBefore(enrollment.getStartDate()) || requested.isAfter(today)) {
            throw ApiException.badRequest("INVALID_END_DATE", "The last day must be between the start date and today");
        }
        return requested;
    }

    /** Periods must not overlap, otherwise one session would be charged twice. */
    private static void requireValidStart(LocalDate startDate, List<Enrollment> periods) {
        LocalDate today = BusinessTime.today();
        if (startDate.isBefore(today.minusYears(MAX_YEARS_BACK))
                || startDate.isAfter(today.plusYears(MAX_YEARS_AHEAD))) {
            throw ApiException.badRequest("INVALID_START_DATE", "The start date is too far from today");
        }
        boolean overlaps = periods.stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.WITHDRAWN && !e.getEndDate().isBefore(e.getStartDate()))
                .anyMatch(e -> !startDate.isAfter(e.getEndDate()));
        if (overlaps) {
            throw ApiException.conflict("ENROLLMENT_OVERLAP", "The start date must be after the previous last day");
        }
    }

    private StudyClass lockClass(UUID orgId, UUID id) {
        return classes.findForUpdateByIdAndOrgId(id, orgId)
                .orElseThrow(() -> new NotFoundException("Class not found"));
    }

    private static Map<String, ?> snapshot(Enrollment e) {
        return Map.of("classId", e.getStudyClass().getId(), "studentId", e.getStudent().getId(),
                "startDate", e.getStartDate().toString(), "endDate", String.valueOf(e.getEndDate()),
                "status", e.getStatus(), "discount", e.getDiscount().type() + " " + e.getDiscount().value());
    }
}
