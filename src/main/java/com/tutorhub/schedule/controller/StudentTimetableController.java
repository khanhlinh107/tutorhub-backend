package com.tutorhub.schedule.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.schedule.dto.StudentTimetableDtos.StudentAttendance;
import com.tutorhub.schedule.dto.StudentTimetableDtos.StudentLesson;
import com.tutorhub.schedule.service.StudentTimetableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students/{studentId}")
@Tag(name = "Student portal")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class StudentTimetableController {

    private final StudentTimetableService service;

    public StudentTimetableController(StudentTimetableService service) {
        this.service = service;
    }

    @GetMapping("/lessons")
    @Operation(summary = "Lessons of a student between two days, both inclusive, at most 62 days")
    public List<StudentLesson> lessons(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID studentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.lessons(user, studentId, from, to);
    }

    @GetMapping("/attendance")
    @Operation(summary = "How many lessons of a month the student attended")
    public StudentAttendance attendance(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID studentId,
            @RequestParam YearMonth month) {
        return service.attendance(user, studentId, month);
    }
}
