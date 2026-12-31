package com.tutorhub.learning.dto;

import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.learning.entity.Material;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class MaterialDtos {

    private MaterialDtos() {
    }

    public record MaterialResponse(UUID id, UUID classId, String className, String subject, String title,
            String description, FileResponse file, String addedBy, Instant addedAt) {

        public static MaterialResponse of(Material m, FileResponse file, String addedBy) {
            return new MaterialResponse(m.getId(), m.getStudyClass().getId(), m.getStudyClass().getName(),
                    m.getStudyClass().getSubject(), m.getTitle(), m.getDescription(), file, addedBy,
                    m.getCreatedAt());
        }
    }

    /** @param fileId from POST /api/files */
    public record AddMaterialRequest(@NotBlank @Size(max = 200) String title, @Size(max = 500) String description,
            @NotNull UUID fileId) {
    }

    public record UpdateMaterialRequest(@NotBlank @Size(max = 200) String title,
            @Size(max = 500) String description) {
    }
}
