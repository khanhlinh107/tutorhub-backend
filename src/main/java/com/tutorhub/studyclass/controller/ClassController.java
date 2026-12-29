package com.tutorhub.studyclass.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.studyclass.dto.ClassDtos.AssignTeacherRequest;
import com.tutorhub.studyclass.dto.ClassDtos.ClassResponse;
import com.tutorhub.studyclass.dto.ClassDtos.CreateClassRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollmentResponse;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateClassRequest;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateEnrollmentRequest;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.studyclass.service.EnrollmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/classes")
@Tag(name = "Classes", description = "FR05 - OWNER manages; TEACHER reads assigned classes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ClassController {

    private final ClassService service;
    private final EnrollmentService enrollments;

    public ClassController(ClassService service, EnrollmentService enrollments) {
        this.service = service;
        this.enrollments = enrollments;
    }

    @GetMapping
    @Operation(summary = "List classes with their size, including drafts and closed ones for OWNER")
    public List<ClassResponse> list(@AuthenticationPrincipal CurrentUser user) {
        return service.list(user);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a class")
    public ClassResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a class")
    public ClassResponse create(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody CreateClassRequest request) {
        return service.create(user, request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update the details, close or reopen")
    public ClassResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateClassRequest request) {
        return service.update(user, id, request);
    }

    @PostMapping("/{id}/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Assign a teacher (centers on the Business plan)")
    public ClassResponse assignTeacher(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody AssignTeacherRequest request) {
        return service.assignTeacher(user, id, request.teacherId());
    }

    @DeleteMapping("/{id}/teachers/{teacherId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "End an assignment; the teacher loses access to the class at once")
    public void unassignTeacher(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @PathVariable UUID teacherId) {
        service.unassignTeacher(user, id, teacherId);
    }

    @GetMapping("/{id}/enrollments")
    @Operation(summary = "List current and past students of a class")
    public List<EnrollmentResponse> listEnrollments(@AuthenticationPrincipal CurrentUser user,
            @PathVariable UUID id) {
        return enrollments.list(user, id);
    }

    @PostMapping("/{id}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Enroll a student; 409 when already enrolled or the class is full")
    public EnrollmentResponse enroll(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody EnrollRequest request) {
        return enrollments.enroll(user, id, request);
    }

    @PatchMapping("/{id}/enrollments/{enrollmentId}")
    @Operation(summary = "Correct the start date, or withdraw the student and keep the history")
    public EnrollmentResponse updateEnrollment(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @PathVariable UUID enrollmentId, @Valid @RequestBody UpdateEnrollmentRequest request) {
        return enrollments.update(user, id, enrollmentId, request);
    }
}
