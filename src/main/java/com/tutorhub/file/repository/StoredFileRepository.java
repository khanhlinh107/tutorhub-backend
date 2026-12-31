package com.tutorhub.file.repository;

import com.tutorhub.file.entity.StoredFile;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    Optional<StoredFile> findByIdAndOrgId(UUID id, UUID orgId);

    /** Files of these assignments, submissions or materials, in the order they were uploaded. */
    @Query("""
            select f from StoredFile f
            where f.orgId = :orgId
              and (f.assignmentId in :ownerIds or f.submissionId in :ownerIds or f.materialId in :ownerIds)
            order by f.createdAt, f.name""")
    List<StoredFile> findOf(UUID orgId, Collection<UUID> ownerIds);

    /** Files this person uploaded that belong to nothing yet, newest first; locked, so they can only be used once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select f from StoredFile f
            where f.orgId = :orgId and f.uploadedBy = :userId
              and f.assignmentId is null and f.submissionId is null and f.materialId is null
            order by f.createdAt desc, f.id""")
    List<StoredFile> findWaiting(UUID orgId, UUID userId);
}
