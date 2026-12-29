package com.tutorhub.room.dto;

import com.tutorhub.room.entity.Room;
import com.tutorhub.room.entity.RoomStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class RoomDtos {

    private RoomDtos() {
    }

    public record RoomResponse(UUID id, String name, int capacity, RoomStatus status) {

        public static RoomResponse of(Room r) {
            return new RoomResponse(r.getId(), r.getName(), r.getCapacity(), r.getStatus());
        }
    }

    public record CreateRoomRequest(@NotBlank @Size(max = 80) String name,
            @NotNull @Min(1) @Max(1000) Integer capacity) {
    }

    /** Missing fields keep their current value. */
    public record UpdateRoomRequest(@Size(max = 80) @Pattern(regexp = ".*\\S.*") String name,
            @Min(1) @Max(1000) Integer capacity, RoomStatus status) {
    }
}
