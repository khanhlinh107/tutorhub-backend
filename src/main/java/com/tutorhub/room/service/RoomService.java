package com.tutorhub.room.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.room.dto.RoomDtos.CreateRoomRequest;
import com.tutorhub.room.dto.RoomDtos.RoomResponse;
import com.tutorhub.room.dto.RoomDtos.UpdateRoomRequest;
import com.tutorhub.room.entity.Room;
import com.tutorhub.room.repository.RoomRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rooms of one center. Every lookup is scoped by the caller's organization. */
@Service
@Transactional(readOnly = true)
public class RoomService {

    private final RoomRepository rooms;
    private final OrganizationService organizations;
    private final PlanService plans;

    public RoomService(RoomRepository rooms, OrganizationService organizations, PlanService plans) {
        this.rooms = rooms;
        this.organizations = organizations;
        this.plans = plans;
    }

    public List<RoomResponse> list(CurrentUser user) {
        requireCenter(user);
        return rooms.findByOrgIdOrderByName(user.orgId()).stream().map(RoomResponse::of).toList();
    }

    @Transactional
    public RoomResponse create(CurrentUser user, CreateRoomRequest request) {
        requireCenter(user);
        String name = request.name().strip();
        requireNameFree(user.orgId(), name, null);
        return RoomResponse.of(rooms.save(new Room(user.orgId(), name, request.capacity())));
    }

    @Transactional
    public RoomResponse update(CurrentUser user, UUID id, UpdateRoomRequest request) {
        requireCenter(user);
        Room room = rooms.findByIdAndOrgId(id, user.orgId())
                .orElseThrow(() -> new NotFoundException("Room not found"));
        if (request.name() != null) {
            String name = request.name().strip();
            requireNameFree(user.orgId(), name, id);
            room.setName(name);
        }
        if (request.capacity() != null) {
            room.setCapacity(request.capacity());
        }
        if (request.status() != null) {
            room.setStatus(request.status());
        }
        return RoomResponse.of(room);
    }

    private void requireNameFree(UUID orgId, String name, UUID ownId) {
        rooms.findByOrgIdAndNameIgnoreCase(orgId, name).filter(r -> !r.getId().equals(ownId)).ifPresent(r -> {
            throw ApiException.conflict("ROOM_NAME_TAKEN", "A room with this name already exists");
        });
    }

    private void requireCenter(CurrentUser user) {
        plans.requireCenterFeature(organizations.getEntity(user.orgId()), Feature.ROOMS);
    }
}
