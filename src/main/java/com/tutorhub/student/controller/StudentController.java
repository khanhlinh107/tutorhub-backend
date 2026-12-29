package com.tutorhub.student.controller;

import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.student.dto.GuardianDtos.LinkGuardianRequest;
import com.tutorhub.student.dto.ImportDtos.ImportResult;
import com.tutorhub.student.dto.StudentDtos.InviteStudentRequest;
import com.tutorhub.student.dto.StudentDtos.LinkedGuardian;
import com.tutorhub.student.dto.StudentDtos.StudentDetail;
import com.tutorhub.student.dto.StudentDtos.StudentProfile;
import com.tutorhub.student.dto.StudentDtos.StudentResponse;
import com.tutorhub.student.dto.StudentDtos.UpdateStudentRequest;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.service.GuardianService;
import com.tutorhub.student.service.StudentAccountService;
import com.tutorhub.student.service.StudentImportService;
import com.tutorhub.student.service.StudentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/students")
@Tag(name = "Students", description = "FR04 - OWNER manages; TEACHER, PARENT and STUDENT read what belongs to them")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class StudentController {

    private final StudentService service;
    private final GuardianService guardians;
    private final StudentAccountService accounts;
    private final StudentImportService imports;

    public StudentController(StudentService service, GuardianService guardians, StudentAccountService accounts,
            StudentImportService imports) {
        this.service = service;
        this.guardians = guardians;
        this.accounts = accounts;
        this.imports = imports;
    }

    @GetMapping
    @Operation(summary = "Search students by name or code (accents optional)")
    public PageResponse<StudentResponse> list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) String q, @RequestParam(required = false) ProfileStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, q, status, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a profile with its enrollment history; guardians and account only for OWNER")
    public StudentDetail get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a student; the code is generated when missing")
    public StudentDetail create(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody StudentProfile request) {
        return service.create(user, request);
    }

    @GetMapping("/import/template")
    @Operation(summary = "Download the empty Excel template (Premium or Business)")
    public ResponseEntity<byte[]> importTemplate(@AuthenticationPrincipal CurrentUser user) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mau-nhap-hoc-sinh.xlsx\"")
                .body(imports.template(user));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Import students from Excel; any wrong row stops the file and is listed in errors")
    public ImportResult importStudents(@AuthenticationPrincipal CurrentUser user, @RequestPart MultipartFile file,
            @RequestParam(defaultValue = "false") boolean preview) throws IOException {
        return imports.importFile(user, file.getBytes(), preview);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update the profile, archive or restore")
    public StudentDetail update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateStudentRequest request) {
        return service.update(user, id, request);
    }

    @PostMapping("/{id}/guardians")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Link an existing or a new guardian")
    public LinkedGuardian linkGuardian(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody LinkGuardianRequest request) {
        return guardians.link(user, id, request);
    }

    @DeleteMapping("/{id}/guardians/{guardianId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "End the link; the guardian loses access at once and the history is kept")
    public void unlinkGuardian(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @PathVariable UUID guardianId) {
        guardians.unlink(user, id, guardianId);
    }

    @PostMapping("/{id}/invitation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Invite the student to open an account; replaces an earlier invitation")
    public void invite(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody InviteStudentRequest request) {
        accounts.inviteStudent(user, id, request.email());
    }
}
