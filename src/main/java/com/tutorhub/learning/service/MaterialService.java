package com.tutorhub.learning.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.file.entity.FileOwner;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.dto.MaterialDtos.AddMaterialRequest;
import com.tutorhub.learning.dto.MaterialDtos.MaterialResponse;
import com.tutorhub.learning.dto.MaterialDtos.UpdateMaterialRequest;
import com.tutorhub.learning.entity.Material;
import com.tutorhub.learning.repository.MaterialRepository;
import com.tutorhub.student.service.StudentAccess;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.service.ClassService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The library of each class (FR17): its teachers add files, its current students and their parents read them. */
@Service
@Transactional(readOnly = true)
public class MaterialService {

    private final MaterialRepository materials;
    private final ClassService classes;
    private final StudentAccess students;
    private final FileService files;
    private final UserRepository users;
    private final AuditService audit;

    public MaterialService(MaterialRepository materials, ClassService classes, StudentAccess students,
            FileService files, UserRepository users, AuditService audit) {
        this.materials = materials;
        this.classes = classes;
        this.students = students;
        this.files = files;
        this.users = users;
        this.audit = audit;
    }

    public PageResponse<MaterialResponse> list(CurrentUser user, UUID classId, String query, int page, int size) {
        Set<UUID> classIds = classId == null ? classes.visibleIds(user)
                : Set.of(classes.requireVisible(user, classId).getId());
        return search(user.orgId(), classIds, query, page, size);
    }

    /** Materials of the classes the student is in now, or of one of them. */
    public PageResponse<MaterialResponse> listFor(CurrentUser user, UUID studentId, UUID classId, String query,
            int page, int size) {
        Set<UUID> classIds = students.require(user, studentId).enrollments().stream().filter(Enrollment::isCurrent)
                .map(e -> e.getStudyClass().getId()).filter(id -> classId == null || id.equals(classId))
                .collect(Collectors.toSet());
        return search(user.orgId(), classIds, query, page, size);
    }

    private PageResponse<MaterialResponse> search(UUID orgId, Set<UUID> classIds, String query, int page, int size) {
        Page<Material> found = materials.search(orgId, classIds, SearchText.containsPattern(query == null ? "" : query),
                PageResponse.request(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));
        Map<UUID, List<FileResponse>> attached = files.ofEach(orgId,
                found.getContent().stream().map(Material::getId).toList());
        Map<UUID, String> names = users.findAllById(found.getContent().stream().map(Material::getAddedBy)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return PageResponse.of(found, m -> MaterialResponse.of(m, attached.get(m.getId()).getFirst(),
                names.get(m.getAddedBy())));
    }

    @Transactional
    public MaterialResponse add(CurrentUser user, UUID classId, AddMaterialRequest request) {
        StudyClass studyClass = classes.lockVisible(user, classId);
        AssignmentService.requireOpen(studyClass);
        Material m = materials.save(new Material(studyClass, user.userId(), request.title().strip(),
                AssignmentService.blankToNull(request.description())));
        files.replace(user, FileOwner.MATERIAL, m.getId(), List.of(request.fileId()));
        audit.record(user, user.orgId(), "MATERIAL_ADDED", "material", m.getId(), null, snapshot(m));
        return describe(m);
    }

    @Transactional
    public MaterialResponse update(CurrentUser user, UUID id, UpdateMaterialRequest request) {
        Material m = require(user, id);
        Map<String, ?> before = snapshot(m);
        m.setDetails(request.title().strip(), AssignmentService.blankToNull(request.description()));
        Map<String, ?> after = snapshot(m);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "MATERIAL_UPDATED", "material", id, before, after);
        }
        return describe(m);
    }

    /** Deletes the file for good; the audit log keeps its name. */
    @Transactional
    public void remove(CurrentUser user, UUID id) {
        Material m = require(user, id);
        audit.record(user, user.orgId(), "MATERIAL_REMOVED", "material", id, snapshot(m), null);
        files.deleteOf(user.orgId(), id);
        materials.delete(m);
    }

    private Material require(CurrentUser user, UUID id) {
        return materials.findByIdAndOrgId(id, user.orgId())
                .filter(m -> classes.visibleIds(user).contains(m.getStudyClass().getId()))
                .orElseThrow(() -> new NotFoundException("Material not found"));
    }

    private MaterialResponse describe(Material m) {
        return MaterialResponse.of(m, files.of(m.getOrgId(), m.getId()).getFirst(),
                users.findById(m.getAddedBy()).map(User::getFullName).orElse(null));
    }

    private Map<String, ?> snapshot(Material m) {
        return Map.of("classId", m.getStudyClass().getId(), "title", m.getTitle(),
                "description", String.valueOf(m.getDescription()),
                "file", files.of(m.getOrgId(), m.getId()).getFirst().name());
    }
}
