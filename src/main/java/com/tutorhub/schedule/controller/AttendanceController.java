package com.tutorhub.schedule.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceSheet;
import com.tutorhub.schedule.dto.AttendanceDtos.MonthlyAttendance;
import com.tutorhub.schedule.dto.AttendanceDtos.SaveAttendanceRequest;
import com.tutorhub.schedule.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Attendance", description = "FR08 - OWNER, and TEACHER for assigned classes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AttendanceController {

    private final AttendanceService service;

    public AttendanceController(AttendanceService service) {
        this.service = service;
    }

    @GetMapping("/sessions/{id}/attendance")
    @Operation(summary = "Students of a lesson with their saved status and the changes made later")
    public AttendanceSheet get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.get(user, id);
    }

    @PutMapping("/sessions/{id}/attendance")
    @Operation(summary = "Save the attendance of a lesson in one request; 409 when somebody else saved it meanwhile")
    public AttendanceSheet save(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody SaveAttendanceRequest request) {
        return service.save(user, id, request);
    }

    @GetMapping("/classes/{classId}/attendance")
    @Operation(summary = "Attendance of a class in one month (yyyy-MM), with a percentage per student")
    public MonthlyAttendance month(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @RequestParam YearMonth month) {
        return service.month(user, classId, month);
    }
}
