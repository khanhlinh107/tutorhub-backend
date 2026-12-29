package com.tutorhub.room.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.room.dto.RoomDtos.CreateRoomRequest;
import com.tutorhub.room.dto.RoomDtos.RoomResponse;
import com.tutorhub.room.dto.RoomDtos.UpdateRoomRequest;
import com.tutorhub.room.service.RoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
@Tag(name = "Rooms", description = "FR03 - centers on the Business plan (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class RoomController {

    private final RoomService service;

    public RoomController(RoomService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List rooms, including archived ones")
    public List<RoomResponse> list(@AuthenticationPrincipal CurrentUser user) {
        return service.list(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a room")
    public RoomResponse create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody CreateRoomRequest request) {
        return service.create(user, request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Rename, resize, archive or restore a room")
    public RoomResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateRoomRequest request) {
        return service.update(user, id, request);
    }
}
