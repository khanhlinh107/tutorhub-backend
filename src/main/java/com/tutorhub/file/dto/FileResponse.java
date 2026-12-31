package com.tutorhub.file.dto;

import com.tutorhub.file.entity.FileType;
import com.tutorhub.file.entity.StoredFile;
import java.util.UUID;

/** @param size in bytes */
public record FileResponse(UUID id, String name, FileType type, int size) {

    public static FileResponse of(StoredFile f) {
        return new FileResponse(f.getId(), f.getName(), f.getType(), f.getSize());
    }
}
