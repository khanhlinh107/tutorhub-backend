package com.tutorhub.learning.controller;

import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.learning.dto.MaterialDtos.MaterialResponse;
import com.tutorhub.learning.dto.StudentWorkDtos.StudentAssignment;
import com.tutorhub.learning.dto.StudentWorkDtos.StudentAssignmentDetail;
import com.tutorhub.learning.dto.StudentWorkDtos.SubmitRequest;
import com.tutorhub.learning.service.HomeworkService;
import com.tutorhub.learning.service.MaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Student portal", description = "FR14, FR16 - what one student sees: STUDENT for themselves, PARENT for "
        + "linked children, OWNER and TEACHER for their students. Grades appear only after they are published")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class HomeworkController {

    private final HomeworkService homework;
    private final MaterialService materials;

    public HomeworkController(HomeworkService homework, MaterialService materials) {
        this.homework = homework;
        this.materials = materials;
    }

    @GetMapping("/students/{studentId}/assignments")
    @Operation(summary = "Assignments of a student, latest deadline first")
    public List<StudentAssignment> assignments(@AuthenticationPrincipal CurrentUser user,
            @PathVariable UUID studentId) {
        return homework.list(user, studentId);
    }

    @GetMapping("/students/{studentId}/assignments/{id}")
    @Operation(summary = "One assignment with the work and the published grade of the student")
    public StudentAssignmentDetail assignment(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID studentId,
            @PathVariable UUID id) {
        return homework.get(user, studentId, id);
    }

    @GetMapping("/students/{studentId}/materials")
    @Operation(summary = "Search the materials of the classes the student is in now, newest first")
    public PageResponse<MaterialResponse> materials(@AuthenticationPrincipal CurrentUser user,
            @PathVariable UUID studentId, @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return materials.listFor(user, studentId, classId, q, page, size);
    }

    @PostMapping("/assignments/{id}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Hand in work, or replace it until the deadline when the teacher allows it (STUDENT)")
    public StudentAssignmentDetail submit(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody SubmitRequest request) {
        return homework.submit(user, id, request);
    }
}
