package com.tutorhub.registration.dto;

import com.tutorhub.registration.entity.RegistrationRequest;
import com.tutorhub.registration.entity.RegistrationStatus;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.tuition.dto.FeeDtos.CurrentFee;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class RegistrationDtos {

    private RegistrationDtos() {
    }

    /** What anyone may see: never students, teachers or contact details. */
    public record AdmissionsPage(String organizationName, List<OpenClass> classes) {
    }

    /** {@code fee} is this month's price, or null when none was set. */
    public record OpenClass(UUID id, String name, String subject, String info, long freePlaces, CurrentFee fee) {
    }

    public record SubmitRegistration(@NotNull UUID classId,
            @NotBlank @Size(max = 120) String studentName,
            @Past LocalDate dateOfBirth,
            @NotBlank @Size(max = 120) String guardianName,
            @NotNull Relationship relationship,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 20) @Pattern(regexp = "\\+?[0-9][0-9 .-]{7,18}") String phone) {
    }

    public record VerifiedRegistration(String organizationName, String className, String studentName) {
    }

    /** {@code matches} is only filled while the request is open. {@code studentId} is set once approved. */
    public record RegistrationResponse(UUID id, UUID classId, String className, long freePlaces, String studentName,
            LocalDate dateOfBirth, String guardianName, Relationship relationship, String email, String phone,
            RegistrationStatus status, Instant submittedAt, Instant decidedAt, String note, UUID studentId,
            List<StudentMatch> matches) {

        public static RegistrationResponse of(RegistrationRequest r, long freePlaces, List<StudentMatch> matches) {
            return new RegistrationResponse(r.getId(), r.getStudyClass().getId(), r.getStudyClass().getName(),
                    freePlaces, r.getStudentName(), r.getDateOfBirth(), r.getGuardianName(), r.getRelationship(),
                    r.getContactEmail(), r.getContactPhone(), r.getStatus(), r.getContactVerifiedAt(),
                    r.getDecidedAt(), r.getDecisionNote(),
                    r.getEnrollment() == null ? null : r.getEnrollment().getStudent().getId(), matches);
        }
    }

    /**
     * An existing profile with the same name. {@code sameContact}: a linked guardian has the email of the request.
     * {@code inClass}: the student is already in the requested class.
     */
    public record StudentMatch(UUID id, String code, String fullName, LocalDate dateOfBirth, ProfileStatus status,
            boolean sameContact, boolean inClass) {
    }

    public enum Decision {
        APPROVE,
        WAITLIST,
        REJECT
    }

    /**
     * APPROVE enrolls {@code studentId}, or a new student when it is missing. When profiles with the same name
     * exist, a new student also needs {@code confirmNew}. The note is sent to the family.
     */
    public record DecideRequest(@NotNull Decision decision, UUID studentId, Boolean confirmNew, LocalDate startDate,
            @Size(max = 500) String note) {
    }
}
