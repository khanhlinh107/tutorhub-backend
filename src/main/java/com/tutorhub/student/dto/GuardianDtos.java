package com.tutorhub.student.dto;

import com.tutorhub.student.entity.Guardian;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.student.entity.Student;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class GuardianDtos {

    private GuardianDtos() {
    }

    public enum AccountStatus {
        NONE,
        INVITED,
        ACTIVE
    }

    /** {@code email} is the account's address, or the address that was invited. */
    public record AccountResponse(AccountStatus status, String email) {
    }

    public record GuardianResponse(UUID id, String fullName, String email, String phone, ProfileStatus status,
            AccountStatus account, List<StudentRef> students) {

        public static GuardianResponse of(Guardian g, AccountStatus account, List<StudentRef> students) {
            return new GuardianResponse(g.getId(), g.getFullName(), g.getEmail(), g.getPhone(), g.getStatus(),
                    account, students);
        }
    }

    public record StudentRef(UUID id, String fullName) {

        public static StudentRef of(Student s) {
            return new StudentRef(s.getId(), s.getFullName());
        }
    }

    /** At least one of email and phone is required. */
    public record GuardianProfile(@NotBlank @Size(max = 120) String fullName,
            @Email @Size(max = 254) String email,
            @Size(max = 20) @Pattern(regexp = "\\+?[0-9][0-9 .-]{7,18}") String phone) {
    }

    /** The profile fields always change together; a missing part keeps its current value. */
    public record UpdateGuardianRequest(@Valid GuardianProfile profile, ProfileStatus status) {
    }

    /** Send either {@code guardianId} of an existing guardian or {@code profile} of a new one. */
    public record LinkGuardianRequest(UUID guardianId, @Valid GuardianProfile profile,
            @NotNull Relationship relationship) {
    }
}
