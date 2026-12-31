package com.tutorhub.learning.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.service.FileAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/files")
@Tag(name = "Files", description = "FR15-FR17 - PDF, Word and pictures up to 10 MB. Upload first, then send the id "
        + "with an assignment, a submission or a material")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class FileController {

    private final FileService files;
    private final FileAccess access;

    public FileController(FileService files, FileAccess access) {
        this.files = files;
        this.access = access;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload a file; it is deleted after a day when nothing uses it")
    public FileResponse upload(@AuthenticationPrincipal CurrentUser user, @RequestPart MultipartFile file)
            throws IOException {
        return files.upload(user, file.getOriginalFilename(), file.getBytes());
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Download a file, for the members of its class only")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        FileAccess.Download download = access.open(user, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.file().getType().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.file().getName(), StandardCharsets.UTF_8).build().toString())
                .body(download.content());
    }
}
