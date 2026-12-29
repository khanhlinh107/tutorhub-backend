package com.tutorhub.student.dto;

import com.tutorhub.student.dto.GuardianDtos.AccountResponse;
import com.tutorhub.student.dto.GuardianDtos.GuardianResponse;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.student.entity.Student;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.EnrollmentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class StudentDtos {

    private StudentDtos() {
    }

    /** {@code classes} lists the classes the student is in now, limited to what the caller may see. */
    public record StudentResponse(UUID id, String code, String fullName, LocalDate dateOfBirth, ProfileStatus status,
            List<ClassRef> classes) {

        public static StudentResponse of(Student s, List<ClassRef> classes) {
            return new StudentResponse(s.getId(), s.getCode(), s.getFullName(), s.getDateOfBirth(), s.getStatus(),
                    classes);
        }
    }

    public record ClassRef(UUID id, String name) {
    }

    /** {@code account} and {@code guardians} are only filled for the owner. */
    public record StudentDetail(UUID id, String code, String fullName, LocalDate dateOfBirth, ProfileStatus status,
            List<StudentEnrollment> enrollments, AccountResponse account, List<LinkedGuardian> guardians) {
    }

    /** Both dates are inclusive. {@code endDate} before {@code startDate} means the student never started. */
    public record StudentEnrollment(UUID id, UUID classId, String className, String subject, LocalDate startDate,
            LocalDate endDate, EnrollmentStatus status) {

        public static StudentEnrollment of(Enrollment e) {
            return new StudentEnrollment(e.getId(), e.getStudyClass().getId(), e.getStudyClass().getName(),
                    e.getStudyClass().getSubject(), e.getStartDate(), e.getEndDate(), e.getStatus());
        }
    }

    public record LinkedGuardian(Relationship relationship, GuardianResponse guardian) {
    }

    /** A missing code is generated when creating and kept when updating. */
    public record StudentProfile(@NotBlank @Size(max = 120) String fullName,
            @Pattern(regexp = "[A-Za-z0-9._-]{1,30}") String code,
            @Past LocalDate dateOfBirth) {
    }

    /** The profile fields always change together; a missing part keeps its current value. */
    public record UpdateStudentRequest(@Valid StudentProfile profile, ProfileStatus status) {
    }

    public record InviteStudentRequest(@NotBlank @Email @Size(max = 254) String email) {
    }
}
