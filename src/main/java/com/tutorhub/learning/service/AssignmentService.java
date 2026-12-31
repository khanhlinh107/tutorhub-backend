package com.tutorhub.learning.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.PersonNames;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.file.entity.FileOwner;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentDetail;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentDetails;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentList;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentRow;
import com.tutorhub.learning.dto.AssignmentDtos.CreateAssignmentRequest;
import com.tutorhub.learning.dto.AssignmentDtos.StudentWork;
import com.tutorhub.learning.dto.AssignmentDtos.UpdateAssignmentRequest;
import com.tutorhub.learning.dto.AssignmentDtos.Work;
import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.AssignmentStatus;
import com.tutorhub.learning.entity.Submission;
import com.tutorhub.learning.repository.AssignmentRepository;
import com.tutorhub.learning.repository.AssignmentRepository.StatusCount;
import com.tutorhub.learning.repository.SubmissionRepository;
import com.tutorhub.learning.repository.SubmissionRepository.Mark;
import com.tutorhub.student.entity.Student;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.service.ClassService;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Homework as the owner and the teachers of a class see it (FR15). */
@Service
@Transactional(readOnly = true)
public class AssignmentService {

    private static final int MAX_YEARS_AHEAD = 1;

    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final EnrollmentRepository enrollments;
    private final ClassService classes;
    private final FileService files;
    private final AuditService audit;

    public AssignmentService(AssignmentRepository assignments, SubmissionRepository submissions,
            EnrollmentRepository enrollments, ClassService classes, FileService files, AuditService audit) {
        this.assignments = assignments;
        this.submissions = submissions;
        this.enrollments = enrollments;
        this.classes = classes;
        this.files = files;
        this.audit = audit;
    }

    /** What is due next comes first, except in the history of closed assignments. */
    public AssignmentList list(CurrentUser user, AssignmentStatus status, UUID classId, int page, int size) {
        Set<UUID> classIds = classId == null ? classes.visibleIds(user)
                : Set.of(classes.requireVisible(user, classId).getId());
        Sort.Direction direction = status == AssignmentStatus.CLOSED ? Sort.Direction.DESC : Sort.Direction.ASC;
        Page<Assignment> found = assignments.findByOrgIdAndStudyClassIdInAndStatus(user.orgId(), classIds, status,
                PageResponse.request(page, size, Sort.by(direction, "dueAt").and(Sort.by("id"))));
        Map<AssignmentStatus, Long> counts = assignments.countByStatus(user.orgId(), classIds).stream()
                .collect(Collectors.toMap(StatusCount::getStatus, StatusCount::getAssignments));
        return new AssignmentList(counts.getOrDefault(AssignmentStatus.DRAFT, 0L),
                counts.getOrDefault(AssignmentStatus.PUBLISHED, 0L), counts.getOrDefault(AssignmentStatus.CLOSED, 0L),
                rows(user.orgId(), found.getContent()), found.getNumber(), found.getSize(), found.getTotalElements());
    }

    private List<AssignmentRow> rows(UUID orgId, List<Assignment> found) {
        if (found.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = found.stream().map(Assignment::getId).toList();
        Map<UUID, List<FileResponse>> attached = files.ofEach(orgId, ids);
        Map<UUID, List<Mark>> marks = submissions.findMarks(orgId, ids).stream()
                .collect(Collectors.groupingBy(Mark::getAssignmentId));
        Map<UUID, List<Enrollment>> members = enrollments.findByOrgIdAndStudyClassIdIn(orgId,
                        found.stream().map(a -> a.getStudyClass().getId()).distinct().toList()).stream()
                .collect(Collectors.groupingBy(e -> e.getStudyClass().getId()));
        return found.stream().map(a -> {
            List<Mark> work = marks.getOrDefault(a.getId(), List.of());
            Set<UUID> expected = members.getOrDefault(a.getStudyClass().getId(), List.of()).stream()
                    .filter(a::isFor).map(e -> e.getStudent().getId()).collect(Collectors.toCollection(HashSet::new));
            work.forEach(mark -> expected.add(mark.getStudentId()));
            return new AssignmentRow(a.getId(), a.getStudyClass().getId(), a.getStudyClass().getName(),
                    a.getStudyClass().getSubject(), a.getTitle(), a.getDueAt(), a.isOverdue(), a.getMaxScore(),
                    a.getStatus(), attached.getOrDefault(a.getId(), List.of()).size(), expected.size(), work.size(),
                    (int) work.stream().filter(mark -> mark.getScore() == null).count());
        }).toList();
    }

    public AssignmentDetail get(CurrentUser user, UUID id) {
        Assignment a = require(user, id);
        return describe(a);
    }

    /** The assignment if the caller works with its class; otherwise 404. */
    Assignment require(CurrentUser user, UUID id) {
        return assignments.findByIdAndOrgId(id, user.orgId())
                .filter(a -> classes.visibleIds(user).contains(a.getStudyClass().getId()))
                .orElseThrow(AssignmentService::notFound);
    }

    /** Like {@link #require}, and nobody else changes the assignment, its work or its grades until the commit. */
    Assignment lock(CurrentUser user, UUID id) {
        return assignments.findForUpdateByIdAndOrgId(id, user.orgId())
                .filter(a -> classes.visibleIds(user).contains(a.getStudyClass().getId()))
                .orElseThrow(AssignmentService::notFound);
    }

    @Transactional
    public AssignmentDetail create(CurrentUser user, UUID classId, CreateAssignmentRequest request) {
        if (request.status() == AssignmentStatus.CLOSED) {
            throw invalidStatus();
        }
        StudyClass studyClass = classes.lockVisible(user, classId);
        requireOpen(studyClass);
        Assignment a = new Assignment(studyClass, request.status());
        setDetails(a, request.details());
        assignments.save(a);
        files.replace(user, FileOwner.ASSIGNMENT, a.getId(), request.details().fileIds());
        audit.record(user, user.orgId(), "ASSIGNMENT_CREATED", "assignment", a.getId(), null, snapshot(a));
        return describe(a);
    }

    @Transactional
    public AssignmentDetail update(CurrentUser user, UUID id, UpdateAssignmentRequest request) {
        Assignment a = lock(user, id);
        Map<String, ?> before = snapshot(a);
        if (request.details() != null) {
            AssignmentDetails details = request.details();
            if (details.maxScore() != a.getMaxScore()
                    && submissions.existsByOrgIdAndAssignmentIdAndScoreNotNull(user.orgId(), id)) {
                throw ApiException.conflict("MAX_SCORE_LOCKED", "Work has already been graded with this maximum");
            }
            setDetails(a, details);
            files.replace(user, FileOwner.ASSIGNMENT, id, details.fileIds());
        }
        if (request.status() != null && request.status() != a.getStatus()) {
            changeStatus(a, request.status());
        }
        assignments.flush();
        Map<String, ?> after = snapshot(a);
        if (!before.equals(after)) {
            audit.record(user, user.orgId(), "ASSIGNMENT_UPDATED", "assignment", id, before, after);
        }
        return describe(a);
    }

    /** A published assignment never becomes a draft again, because students may have started. */
    private static void changeStatus(Assignment a, AssignmentStatus status) {
        if (status == AssignmentStatus.DRAFT
                || a.getStatus() == AssignmentStatus.DRAFT && status == AssignmentStatus.CLOSED) {
            throw invalidStatus();
        }
        if (status == AssignmentStatus.PUBLISHED) {
            requireOpen(a.getStudyClass());
            if (a.getStatus() == AssignmentStatus.DRAFT) {
                requireValidDeadline(a.getDueAt());
            }
        }
        a.setStatus(status);
    }

    private static void setDetails(Assignment a, AssignmentDetails details) {
        // Correcting a typo must stay possible after the deadline
        if (a.getTitle() == null || !details.dueAt().equals(a.getDueAt())) {
            requireValidDeadline(details.dueAt());
        }
        a.setDetails(details.title().strip(), blankToNull(details.description()), details.dueAt(), details.maxScore(),
                details.allowResubmit());
    }

    private static void requireValidDeadline(LocalDateTime dueAt) {
        LocalDateTime now = LocalDateTime.now(BusinessTime.ZONE);
        if (dueAt.isBefore(now) || dueAt.isAfter(now.plusYears(MAX_YEARS_AHEAD))) {
            throw ApiException.badRequest("INVALID_DUE_DATE", "The deadline must be within the next year");
        }
    }

    @Transactional
    public void delete(CurrentUser user, UUID id) {
        Assignment a = lock(user, id);
        if (submissions.existsByOrgIdAndAssignmentId(user.orgId(), id)) {
            throw ApiException.conflict("ASSIGNMENT_HAS_WORK", "Students have handed in work; close it instead");
        }
        files.deleteOf(user.orgId(), id);
        assignments.delete(a);
        audit.record(user, user.orgId(), "ASSIGNMENT_DELETED", "assignment", id, snapshot(a), null);
    }

    AssignmentDetail describe(Assignment a) {
        UUID orgId = a.getOrgId();
        StudyClass studyClass = a.getStudyClass();
        Map<UUID, Submission> work = submissions.findByOrgIdAndAssignmentId(orgId, a.getId()).stream()
                .collect(Collectors.toMap(s -> s.getEnrollment().getStudent().getId(), Function.identity()));
        Map<UUID, Student> students = new LinkedHashMap<>();
        enrollments.findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(orgId, studyClass.getId()).stream()
                .filter(e -> a.isFor(e) || work.containsKey(e.getStudent().getId()))
                .forEach(e -> students.put(e.getStudent().getId(), e.getStudent()));
        return new AssignmentDetail(a.getId(), studyClass.getId(), studyClass.getName(), studyClass.getSubject(),
                a.getTitle(), a.getDescription(), a.getDueAt(), a.isOverdue(), a.getMaxScore(), a.isAllowResubmit(),
                a.getStatus(), files.of(orgId, a.getId()), students.values().stream()
                        .sorted(Comparator.comparing(Student::getFullName, PersonNames.BY_GIVEN_NAME))
                        .map(s -> new StudentWork(s.getId(), s.getCode(), s.getFullName(), work(work.get(s.getId()))))
                        .toList());
    }

    private static Work work(Submission s) {
        return s == null ? null : new Work(s.getId(), s.getAttemptNo(), s.getSubmittedAt(), s.getMinutesLate(),
                s.getScore(), s.getGradePublishedAt() != null);
    }

    static void requireOpen(StudyClass studyClass) {
        if (studyClass.getStatus() == ClassStatus.CLOSED) {
            throw ApiException.conflict("CLASS_CLOSED", "The class is closed");
        }
    }

    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private Map<String, ?> snapshot(Assignment a) {
        return Map.of("classId", a.getStudyClass().getId(), "title", a.getTitle(),
                "description", String.valueOf(a.getDescription()), "dueAt", a.getDueAt().toString(),
                "maxScore", a.getMaxScore(), "allowResubmit", a.isAllowResubmit(), "status", a.getStatus(),
                "files", files.of(a.getOrgId(), a.getId()).stream().map(FileResponse::name).toList());
    }

    private static ApiException invalidStatus() {
        return ApiException.badRequest("INVALID_ASSIGNMENT_STATUS", "The assignment cannot get this status");
    }

    static NotFoundException notFound() {
        return new NotFoundException("Assignment not found");
    }
}
