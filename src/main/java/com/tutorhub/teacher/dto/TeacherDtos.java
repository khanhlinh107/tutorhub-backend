package com.tutorhub.teacher.dto;

import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.entity.Membership;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class TeacherDtos {

    private TeacherDtos() {
    }

    /** {@code id} is the membership id, which is what classes will reference. */
    public record TeacherResponse(UUID id, String fullName, String email, AccessStatus status, Instant joinedAt) {

        public static TeacherResponse of(Membership m) {
            return new TeacherResponse(m.getId(), m.getUser().getFullName(), m.getUser().getEmail(),
                    m.getStatus(), m.getCreatedAt());
        }
    }

    public record InvitationResponse(UUID id, String email, Instant expiresAt, boolean expired) {

        public static InvitationResponse of(Invitation i, Instant now) {
            return new InvitationResponse(i.getId(), i.getEmail(), i.getExpiresAt(), !i.isPending(now));
        }
    }

    public record InviteTeacherRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record UpdateTeacherStatusRequest(@NotNull AccessStatus status) {
    }
}
