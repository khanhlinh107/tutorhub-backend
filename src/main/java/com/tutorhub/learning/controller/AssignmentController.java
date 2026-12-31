package com.tutorhub.learning.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentDetail;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentList;
import com.tutorhub.learning.dto.AssignmentDtos.CreateAssignmentRequest;
import com.tutorhub.learning.dto.AssignmentDtos.GradeRequest;
import com.tutorhub.learning.dto.AssignmentDtos.SubmissionDetail;
import com.tutorhub.learning.dto.AssignmentDtos.UpdateAssignmentRequest;
import com.tutorhub.learning.dto.AssignmentDtos.WaitingWork;
import com.tutorhub.learning.entity.AssignmentStatus;
import com.tutorhub.learning.service.AssignmentService;
import com.tutorhub.learning.service.GradingService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Assignments", description = "FR15, FR16 - homework and grading: OWNER, and TEACHER for assigned classes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AssignmentController {

    private final AssignmentService assignments;
    private final GradingService grading;

    public AssignmentController(AssignmentService assignments, GradingService grading) {
        this.assignments = assignments;
        this.grading = grading;
    }

    @GetMapping("/assignments")
    @Operation(summary = "Assignments of one status, of one class or of every class of the caller")
    public AssignmentList list(@AuthenticationPrincipal CurrentUser user, @RequestParam AssignmentStatus status,
            @RequestParam(required = false) UUID classId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return assignments.list(user, status, classId, page, size);
    }

    @GetMapping("/assignments/waiting")
    @Operation(summary = "Assignments with work that nobody has graded yet")
    public List<WaitingWork> waiting(@AuthenticationPrincipal CurrentUser user) {
        return grading.waiting(user);
    }

    @PostMapping("/classes/{classId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an assignment as a draft or publish it at once")
    public AssignmentDetail create(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @Valid @RequestBody CreateAssignmentRequest request) {
        return assignments.create(user, classId, request);
    }

    @GetMapping("/assignments/{id}")
    @Operation(summary = "Get an assignment with the work of every student")
    public AssignmentDetail get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return assignments.get(user, id);
    }

    @PatchMapping("/assignments/{id}")
    @Operation(summary = "Change the details, publish, close or reopen")
    public AssignmentDetail update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateAssignmentRequest request) {
        return assignments.update(user, id, request);
    }

    @DeleteMapping("/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an assignment nobody has handed in work for")
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        assignments.delete(user, id);
    }

    @PostMapping("/assignments/{id}/grades/publish")
    @Operation(summary = "Show all new grades of an assignment to the students")
    public AssignmentDetail publishGrades(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return grading.publish(user, id);
    }

    @GetMapping("/submissions/{id}")
    @Operation(summary = "Get the work of a student")
    public SubmissionDetail submission(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return grading.get(user, id);
    }

    @PatchMapping("/submissions/{id}/grade")
    @Operation(summary = "Grade the work of a student, or correct the grade")
    public SubmissionDetail grade(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody GradeRequest request) {
        return grading.grade(user, id, request);
    }
}
