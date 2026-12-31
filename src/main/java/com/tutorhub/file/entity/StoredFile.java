package com.tutorhub.file.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/** Name, type and owner of an uploaded file. The content is kept under a random key, see FileStorage. */
@Entity
@Table(name = "files")
public class StoredFile extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Column(name = "storage_key", nullable = false, updatable = false, length = 36)
    private String storageKey;

    @Column(name = "name", nullable = false, updatable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 20)
    private FileType type;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int size;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private UUID uploadedBy;

    @Column(name = "assignment_id")
    private UUID assignmentId;

    @Column(name = "submission_id")
    private UUID submissionId;

    @Column(name = "material_id")
    private UUID materialId;

    protected StoredFile() {
    }

    public StoredFile(UUID orgId, UUID uploadedBy, String name, FileType type, int size) {
        this.orgId = orgId;
        this.uploadedBy = uploadedBy;
        this.storageKey = UUID.randomUUID().toString();
        this.name = name;
        this.type = type;
        this.size = size;
    }

    public void attachTo(FileOwner owner, UUID ownerId) {
        assignmentId = owner == FileOwner.ASSIGNMENT ? ownerId : null;
        submissionId = owner == FileOwner.SUBMISSION ? ownerId : null;
        materialId = owner == FileOwner.MATERIAL ? ownerId : null;
    }

    /** Null while the file is only uploaded. */
    public FileOwner getOwner() {
        return assignmentId != null ? FileOwner.ASSIGNMENT
                : submissionId != null ? FileOwner.SUBMISSION : materialId != null ? FileOwner.MATERIAL : null;
    }

    public UUID getOwnerId() {
        return assignmentId != null ? assignmentId : submissionId != null ? submissionId : materialId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getName() {
        return name;
    }

    public FileType getType() {
        return type;
    }

    public int getSize() {
        return size;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }
}
