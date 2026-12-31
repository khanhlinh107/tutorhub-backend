package com.tutorhub.room.repository;

import com.tutorhub.room.entity.Room;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findByOrgIdOrderByName(UUID orgId);

    Optional<Room> findByIdAndOrgId(UUID id, UUID orgId);

    /** Locks the room's timetable while lessons are checked for overlaps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Room> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    Optional<Room> findByOrgIdAndNameIgnoreCase(UUID orgId, String name);
}
