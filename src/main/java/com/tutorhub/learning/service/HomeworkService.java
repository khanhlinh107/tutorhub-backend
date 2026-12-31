package com.tutorhub.learning.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.file.entity.FileOwner;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.dto.StudentWorkDtos.OwnWork;
import com.tutorhub.learning.dto.StudentWorkDtos.StudentAssignment;
import com.tutorhub.learning.dto.StudentWorkDtos.StudentAssignmentDetail;
import com.tutorhub.learning.dto.StudentWorkDtos.SubmitRequest;
import com.tutorhub.learning.dto.StudentWorkDtos.WorkState;
import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.AssignmentStatus;
import com.tutorhub.learning.entity.Submission;
import com.tutorhub.learning.repository.AssignmentRepository;
import com.tutorhub.learning.repository.SubmissionRepository;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.student.service.StudentAccess;
import com.tutorhub.student.service.StudentAccess.VisibleStudent;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Homework as a student and the parents see it (FR14, FR16). They see the assignments of classes the student is in
 * now, and what the student handed in stays readable after leaving.
 */
@Service
@Transactional(readOnly = true)
public class HomeworkService {

    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final StudentAccess students;
    private final FileService files;
    private final UserRepository users;
    private final AuditService audit;

    public HomeworkService(AssignmentRepository assignments, SubmissionRepository submissions, StudentAccess students,
            FileService files, UserRepository users, AuditService audit) {
        this.assignments = assignments;
        this.submissions = submissions;
        this.students = students;
        this.files = files;
        this.users = users;
        this.audit = audit;
    }

    /** Latest deadline first. Not paged: a student has a few classes with some assignments a month. */
    public List<StudentAssignment> list(CurrentUser user, UUID studentId) {
        VisibleStudent student = students.require(user, studentId);
        Set<UUID> classIds = student.enrollments().stream().map(e -> e.getStudyClass().getId())
                .collect(Collectors.toSet());
        Map<UUID, Submission> work = submissions.findByOrgIdAndEnrollmentStudentId(user.orgId(), studentId).stream()
                .collect(Collectors.toMap(s -> s.getAssignment().getId(), Function.identity()));
        List<Assignment> found = assignments.findByOrgIdAndStudyClassIdInAndStatusNot(user.orgId(), classIds,
                        AssignmentStatus.DRAFT).stream()
                .filter(a -> work.containsKey(a.getId()) || membership(a, student.enrollments()).isPresent())
                .sorted(Comparator.comparing(Assignment::getDueAt).reversed()).toList();
        Map<UUID, List<FileResponse>> attached = files.ofEach(user.orgId(),
                found.stream().map(Assignment::getId).toList());
        return found.stream().map(a -> {
            Submission s = work.get(a.getId());
            StudyClass studyClass = a.getStudyClass();
            boolean graded = s != null && s.getGradePublishedAt() != null;
            return new StudentAssignment(a.getId(), studyClass.getId(), studyClass.getName(), studyClass.getSubject(),
                    a.getTitle(), a.getDueAt(), a.isOverdue(), a.getMaxScore(),
                    attached.getOrDefault(a.getId(), List.of()).size(), state(a, s),
                    s == null ? null : s.getSubmittedAt(), graded ? s.getScore() : null,
                    graded ? s.getGradePublishedAt() : null);
        }).toList();
    }

    public StudentAssignmentDetail get(CurrentUser user, UUID studentId, UUID assignmentId) {
        VisibleStudent student = students.require(user, studentId);
        Assignment a = assignments.findByIdAndOrgId(assignmentId, user.orgId())
                .orElseThrow(AssignmentService::notFound);
        return describe(user, a, membership(a, student.enrollments()), work(a, student));
    }

    /** The first hand-in, or a replacement while the teacher allows it. */
    @Transactional
    public StudentAssignmentDetail submit(CurrentUser user, UUID assignmentId, SubmitRequest request) {
        String content = AssignmentService.blankToNull(request.content());
        if (content == null && request.fileIds().isEmpty()) {
            throw ApiException.badRequest("EMPTY_SUBMISSION", "Write a solution or add a file");
        }
        // Serializes two devices of the same student, the teacher's grading and changes of the deadline
        Assignment a = assignments.findForUpdateByIdAndOrgId(assignmentId, user.orgId())
                .orElseThrow(AssignmentService::notFound);
        VisibleStudent student = students.require(user, students.all(user).stream().findFirst()
                .orElseThrow(AssignmentService::notFound).getId());
        Optional<Enrollment> membership = membership(a, student.enrollments());
        Submission work = work(a, student);
        requireReadable(a, membership, work);
        if (work != null && work.getAttemptNo() != request.previousAttempt()
                || work == null && request.previousAttempt() != 0) {
            throw ApiException.conflict("SUBMISSION_CHANGED", "The work was handed in on another device");
        }
        if (!canSubmit(a, membership, work)) {
            throw work == null ? ApiException.conflict("ASSIGNMENT_CLOSED", "The assignment no longer accepts work")
                    : ApiException.conflict("RESUBMIT_NOT_ALLOWED", "This work can no longer be replaced");
        }
        if (work == null) {
            work = new Submission(a, membership.orElseThrow());
        }
        work.handIn(content, Instant.now());
        submissions.saveAndFlush(work);
        files.replace(user, FileOwner.SUBMISSION, work.getId(), request.fileIds());
        audit.record(user, user.orgId(), "WORK_SUBMITTED", "submission", work.getId(), null,
                Map.of("assignment", a.getTitle(), "studentName", student.student().getFullName(),
                        "attemptNo", work.getAttemptNo(), "minutesLate", work.getMinutesLate(),
                        "files", files.of(user.orgId(), work.getId()).stream().map(FileResponse::name).toList()));
        return describe(user, a, membership, work);
    }

    /** The current enrollment that makes this an assignment of the student. */
    static Optional<Enrollment> membership(Assignment a, Collection<Enrollment> enrollments) {
        return a.getStatus() == AssignmentStatus.DRAFT ? Optional.empty()
                : enrollments.stream().filter(e -> e.getStudyClass().getId().equals(a.getStudyClass().getId())
                        && e.isCurrent() && a.isFor(e)).findFirst();
    }

    /** Null without work, and for a teacher of another class of the student. */
    private Submission work(Assignment a, VisibleStudent student) {
        return submissions.findByOrgIdAndAssignmentIdAndEnrollmentStudentId(a.getOrgId(), a.getId(),
                        student.student().getId())
                .filter(s -> student.enrollments().stream().map(Enrollment::getId)
                        .anyMatch(s.getEnrollment().getId()::equals)).orElse(null);
    }

    private static void requireReadable(Assignment a, Optional<Enrollment> membership, Submission work) {
        if (membership.isEmpty() && work == null) {
            throw AssignmentService.notFound();
        }
    }

    private static boolean canSubmit(Assignment a, Optional<Enrollment> membership, Submission work) {
        return membership.isPresent() && a.acceptsWork() && (work == null || work.isReplaceable());
    }

    private static WorkState state(Assignment a, Submission work) {
        if (work != null) {
            return work.getGradePublishedAt() == null ? WorkState.SUBMITTED : WorkState.GRADED;
        }
        return a.acceptsWork() ? WorkState.TODO : WorkState.MISSED;
    }

    private StudentAssignmentDetail describe(CurrentUser user, Assignment a, Optional<Enrollment> membership,
            Submission work) {
        requireReadable(a, membership, work);
        StudyClass studyClass = a.getStudyClass();
        return new StudentAssignmentDetail(a.getId(), studyClass.getId(), studyClass.getName(),
                studyClass.getSubject(), a.getTitle(), a.getDescription(), a.getDueAt(), a.isOverdue(),
                a.getMaxScore(), a.isAllowResubmit(), state(a, work), membership.isPresent(),
                membership.isPresent() ? files.of(a.getOrgId(), a.getId()) : List.of(),
                user.role() == Role.STUDENT && canSubmit(a, membership, work), work == null ? null : own(work));
    }

    private OwnWork own(Submission s) {
        boolean graded = s.getGradePublishedAt() != null;
        return new OwnWork(s.getAttemptNo(), s.getSubmittedAt(), s.getMinutesLate(), s.getContent(),
                files.of(s.getAssignment().getOrgId(), s.getId()), graded ? s.getScore() : null,
                graded ? s.getFeedback() : null,
                graded ? users.findById(s.getGradedBy()).map(User::getFullName).orElse(null) : null);
    }
}
