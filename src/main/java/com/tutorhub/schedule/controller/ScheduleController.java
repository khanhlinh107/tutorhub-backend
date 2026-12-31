package com.tutorhub.schedule.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.schedule.dto.ScheduleDtos.CreateScheduleRequest;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleOptions;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleResponse;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleResult;
import com.tutorhub.schedule.dto.ScheduleDtos.SessionResponse;
import com.tutorhub.schedule.dto.ScheduleDtos.Slot;
import com.tutorhub.schedule.dto.ScheduleDtos.UpdateScheduleRequest;
import com.tutorhub.schedule.dto.ScheduleDtos.UpdateSessionRequest;
import com.tutorhub.schedule.service.ScheduleService;
import com.tutorhub.schedule.service.LessonService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Schedules", description = "FR07 - OWNER, and TEACHER for assigned classes. "
        + "409 SCHEDULE_CONFLICT lists the overlapping lessons in `details`")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ScheduleController {

    private final ScheduleService schedules;
    private final LessonService lessons;

    public ScheduleController(ScheduleService schedules, LessonService lessons) {
        this.schedules = schedules;
        this.lessons = lessons;
    }

    @GetMapping("/classes/{classId}/schedules")
    @Operation(summary = "List the weekly schedules of a class that still run")
    public List<ScheduleResponse> list(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId) {
        return schedules.list(user, classId);
    }

    @GetMapping("/classes/{classId}/schedule-options")
    @Operation(summary = "Teachers and rooms that lessons of a class may use")
    public ScheduleOptions options(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId) {
        return schedules.options(user, classId);
    }

    @PostMapping("/classes/{classId}/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Repeat a lesson weekly and create all lessons of the period")
    public ScheduleResult create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @Valid @RequestBody CreateScheduleRequest request) {
        return schedules.create(user, classId, request);
    }

    @PatchMapping("/schedules/{id}")
    @Operation(summary = "Change or stop a weekly schedule from a day on; held lessons stay")
    public ScheduleResult update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateScheduleRequest request) {
        return schedules.update(user, id, request);
    }

    @GetMapping("/sessions")
    @Operation(summary = "Lessons between two days, both inclusive, at most 62 days")
    public List<SessionResponse> listSessions(@AuthenticationPrincipal CurrentUser user,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID classId) {
        return lessons.list(user, from, to, classId);
    }

    @GetMapping("/sessions/{id}")
    @Operation(summary = "Get a lesson")
    public SessionResponse getSession(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return lessons.get(user, id);
    }

    @PostMapping("/classes/{classId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add one lesson outside the weekly schedule")
    public SessionResponse addSession(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @Valid @RequestBody Slot slot) {
        return lessons.add(user, classId, slot);
    }

    @PatchMapping("/sessions/{id}")
    @Operation(summary = "Move, cancel or restore a lesson")
    public SessionResponse updateSession(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateSessionRequest request) {
        return lessons.update(user, id, request);
    }

    @PostMapping("/sessions/{id}/makeup")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add the make-up lesson of a cancelled lesson")
    public SessionResponse addMakeup(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody Slot slot) {
        return lessons.addMakeup(user, id, slot);
    }
}
