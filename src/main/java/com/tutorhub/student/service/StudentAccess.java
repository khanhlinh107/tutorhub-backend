package com.tutorhub.student.service;

import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.entity.StudentGuardian;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.repository.ClassTeacherRepository;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Which students and enrollments a caller may read (docs/design/permissions.md section 1). */
@Component
public class StudentAccess {

    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final ClassTeacherRepository classTeachers;

    public StudentAccess(StudentRepository students, EnrollmentRepository enrollments,
            ClassTeacherRepository classTeachers) {
        this.students = students;
        this.enrollments = enrollments;
        this.classTeachers = classTeachers;
    }

    /** One student with the enrollments the caller may read, newest first; otherwise 404. */
    public VisibleStudent require(CurrentUser user, UUID studentId) {
        Scope scope = of(user);
        Student student = students.findOne(scope.students().and((s, q, cb) -> cb.equal(s.get("id"), studentId)))
                .orElseThrow(() -> new NotFoundException("Student not found"));
        return new VisibleStudent(student, enrollments
                .findByOrgIdAndStudentIdOrderByStartDateDescCreatedAtDesc(user.orgId(), studentId).stream()
                .filter(scope.enrollments()).toList());
    }

    /** The caller's own profile, or the children of a parent. */
    public List<Student> all(CurrentUser user) {
        return students.findAll(of(user).students());
    }

    public Scope of(CurrentUser user) {
        Specification<Student> sameOrg = (s, q, cb) -> cb.equal(s.get("orgId"), user.orgId());
        return switch (user.role()) {
            case OWNER -> new Scope(sameOrg, e -> true);
            case TEACHER -> {
                Set<UUID> classIds = classTeachers.findVisibleClassIds(user.orgId(), user.membershipId());
                yield new Scope(sameOrg.and(enrolledIn(classIds)), e -> classIds.contains(e.getStudyClass().getId()));
            }
            case PARENT -> new Scope(sameOrg.and(childOf(user.userId())), StudentAccess::published);
            case STUDENT -> new Scope(sameOrg.and((s, q, cb) -> cb.equal(s.get("userId"), user.userId())),
                    StudentAccess::published);
            case SUPER_ADMIN -> throw new IllegalStateException("SUPER_ADMIN has no access to student data");
        };
    }

    /** Includes students who left, because the class history stays visible to its teacher. */
    private static Specification<Student> enrolledIn(Set<UUID> classIds) {
        return (student, query, cb) -> {
            if (classIds.isEmpty()) {
                return cb.disjunction();
            }
            Subquery<Integer> found = query.subquery(Integer.class);
            Root<Enrollment> enrollment = found.from(Enrollment.class);
            return cb.exists(found.select(cb.literal(1)).where(
                    cb.equal(enrollment.get("student"), student),
                    enrollment.get("studyClass").get("id").in(classIds)));
        };
    }

    private static Specification<Student> childOf(UUID userId) {
        return (student, query, cb) -> {
            Subquery<Integer> found = query.subquery(Integer.class);
            Root<StudentGuardian> link = found.from(StudentGuardian.class);
            return cb.exists(found.select(cb.literal(1)).where(
                    cb.equal(link.get("student"), student),
                    cb.equal(link.get("guardian").get("userId"), userId),
                    cb.isNotNull(link.get("confirmedAt")),
                    cb.isTrue(link.get("activeMarker"))));
        };
    }

    private static boolean published(Enrollment e) {
        return e.getStudyClass().getStatus() != ClassStatus.DRAFT;
    }

    public record Scope(Specification<Student> students, Predicate<Enrollment> enrollments) {
    }

    public record VisibleStudent(Student student, List<Enrollment> enrollments) {
    }
}
