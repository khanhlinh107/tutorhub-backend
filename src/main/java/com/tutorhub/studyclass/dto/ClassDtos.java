package com.tutorhub.studyclass.dto;

import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.ClassTeacher;
import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.studyclass.entity.DiscountType;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.EnrollmentStatus;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ClassDtos {

    private ClassDtos() {
    }

    /** The class is full when {@code activeStudents} reaches {@code capacity}. */
    public record ClassResponse(UUID id, String name, String subject, int capacity, long activeStudents,
            ClassStatus status, List<AssignedTeacher> teachers, Admissions admissions) {

        public static ClassResponse of(StudyClass c, long activeStudents, List<AssignedTeacher> teachers) {
            return new ClassResponse(c.getId(), c.getName(), c.getSubject(), c.getCapacity(), activeStudents,
                    c.getStatus(), teachers, new Admissions(c.isEnrollmentOpen(), c.getEnrollmentInfo()));
        }
    }

    /** Whether the class is on the public admissions page, and what families read there. */
    public record Admissions(@NotNull Boolean open, @Size(max = 1000) String info) {
    }

    /** {@code id} is the membership id, the same id as in the teacher list. */
    public record AssignedTeacher(UUID id, String fullName, LocalDate since) {

        public static AssignedTeacher of(ClassTeacher t) {
            return new AssignedTeacher(t.getMembership().getId(), t.getMembership().getUser().getFullName(),
                    t.getStartDate());
        }
    }

    public record ClassDetails(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 80) String subject,
            @NotNull @Min(1) @Max(1000) Integer capacity) {
    }

    /** A missing status means ACTIVE. */
    public record CreateClassRequest(@NotNull @Valid ClassDetails details, ClassStatus status) {
    }

    /** The details always change together; a missing part keeps its current value. */
    public record UpdateClassRequest(@Valid ClassDetails details, ClassStatus status,
            @Valid Admissions admissions) {
    }

    /** {@code teacherId} is the membership id of a teacher or of the owner. */
    public record AssignTeacherRequest(@NotNull UUID teacherId) {
    }

    /**
     * Both dates are inclusive. {@code endDate} before {@code startDate} means the student never started.
     *
     * @param discount null for callers who may not see tuition
     */
    public record EnrollmentResponse(UUID id, UUID studentId, String studentCode, String studentName,
            LocalDate startDate, LocalDate endDate, EnrollmentStatus status, Discount discount) {

        public static EnrollmentResponse of(Enrollment e, boolean withDiscount) {
            return new EnrollmentResponse(e.getId(), e.getStudent().getId(), e.getStudent().getCode(),
                    e.getStudent().getFullName(), e.getStartDate(), e.getEndDate(), e.getStatus(),
                    withDiscount ? e.getDiscount() : null);
        }
    }

    /** A missing start date means today. */
    public record EnrollRequest(@NotNull UUID studentId, LocalDate startDate) {
    }

    /**
     * One change at a time: corrects {@code startDate} of a current enrollment, withdraws the student with status
     * WITHDRAWN and an optional last day (today when missing), or sets the discount, which also works after the
     * student has left, because the last month is invoiced later.
     */
    public record UpdateEnrollmentRequest(LocalDate startDate, EnrollmentStatus status, LocalDate endDate,
            @Valid DiscountRequest discount) {
    }

    /** PERCENT takes a whole number from 1 to 100, AMOUNT whole thousands of VND, NONE no value. */
    public record DiscountRequest(@NotNull DiscountType type, BigDecimal value) {
    }
}
