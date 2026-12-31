package com.tutorhub.learning.controller;

import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.learning.dto.MaterialDtos.AddMaterialRequest;
import com.tutorhub.learning.dto.MaterialDtos.MaterialResponse;
import com.tutorhub.learning.dto.MaterialDtos.UpdateMaterialRequest;
import com.tutorhub.learning.service.MaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
@Tag(name = "Materials", description = "FR17 - files of a class: OWNER, and TEACHER for assigned classes")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MaterialController {

    private final MaterialService service;

    public MaterialController(MaterialService service) {
        this.service = service;
    }

    @GetMapping("/materials")
    @Operation(summary = "Search the materials of one class or of every class of the caller, newest first")
    public PageResponse<MaterialResponse> list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) UUID classId, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, classId, q, page, size);
    }

    @PostMapping("/classes/{classId}/materials")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an uploaded file to a class")
    public MaterialResponse add(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @Valid @RequestBody AddMaterialRequest request) {
        return service.add(user, classId, request);
    }

    @PatchMapping("/materials/{id}")
    @Operation(summary = "Change the title and description")
    public MaterialResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateMaterialRequest request) {
        return service.update(user, id, request);
    }

    @DeleteMapping("/materials/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a material and delete its file")
    public void remove(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        service.remove(user, id);
    }
}
