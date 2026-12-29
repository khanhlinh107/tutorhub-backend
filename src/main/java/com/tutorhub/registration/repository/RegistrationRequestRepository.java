package com.tutorhub.registration.repository;

import com.tutorhub.registration.entity.RegistrationRequest;
import com.tutorhub.registration.entity.RegistrationStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RegistrationRequestRepository extends JpaRepository<RegistrationRequest, UUID> {

    @EntityGraph(attributePaths = {"studyClass", "enrollment"})
    Page<RegistrationRequest> findByOrgIdAndStatus(UUID orgId, RegistrationStatus status, Pageable page);

    /** Only the id: the request itself must be read after the class is locked. */
    @Query("select r.studyClass.id from RegistrationRequest r where r.id = :id and r.orgId = :orgId")
    Optional<UUID> findClassId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RegistrationRequest> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RegistrationRequest> findForUpdateByVerifyTokenHashAndOrgId(String tokenHash, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RegistrationRequest> findForUpdateByStudyClassIdAndContactEmailAndStudentKeyAndOpenMarkerTrue(
            UUID classId, String email, String studentKey);

    /** Personal data that nobody confirmed is not kept. */
    @Modifying
    @Query("""
            delete from RegistrationRequest r where r.studyClass.id = :classId and r.verifyExpiresAt < :now
            and r.status = com.tutorhub.registration.entity.RegistrationStatus.UNVERIFIED""")
    void deleteExpired(UUID classId, Instant now);
}
