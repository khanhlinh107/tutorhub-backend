package com.tutorhub.room.repository;

import com.tutorhub.room.entity.Room;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findByOrgIdOrderByName(UUID orgId);

    Optional<Room> findByIdAndOrgId(UUID id, UUID orgId);

    Optional<Room> findByOrgIdAndNameIgnoreCase(UUID orgId, String name);
}
