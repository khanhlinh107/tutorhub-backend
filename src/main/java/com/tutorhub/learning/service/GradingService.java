package com.tutorhub.learning.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.dto.AssignmentDtos.AssignmentDetail;
import com.tutorhub.learning.dto.AssignmentDtos.GradeRequest;
import com.tutorhub.learning.dto.AssignmentDtos.SubmissionDetail;
import com.tutorhub.learning.dto.AssignmentDtos.WaitingWork;
import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.Submission;
import com.tutorhub.learning.repository.SubmissionRepository;
import com.tutorhub.student.entity.Student;
import com.tutorhub.studyclass.service.ClassService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reading and grading the work of students (FR16). They see a grade only after it is published. */
@Service
@Transactional(readOnly = true)
public class GradingService {

    private final SubmissionRepository submissions;
    private final AssignmentService assignments;
    private final ClassService classes;
    private final FileService files;
    private final UserRepository users;
    private final AuditService audit;

    public GradingService(SubmissionRepository submissions, AssignmentService assignments, ClassService classes,
            FileService files, UserRepository users, AuditService audit) {
        this.submissions = submissions;
        this.assignments = assignments;
        this.classes = classes;
        this.files = files;
        this.users = users;
        this.audit = audit;
    }

    public List<WaitingWork> waiting(CurrentUser user) {
        return submissions.findWaiting(user.orgId(), classes.visibleIds(user)).stream()
                .map(w -> new WaitingWork(w.getAssignmentId(), w.getTitle(), w.getClassId(), w.getClassName(),
                        w.getWaiting())).toList();
    }

    public SubmissionDetail get(CurrentUser user, UUID id) {
        Submission s = submissions.findByIdAndOrgId(id, user.orgId())
                .filter(found -> classes.visibleIds(user).contains(found.getAssignment().getStudyClass().getId()))
                .orElseThrow(GradingService::notFound);
        return describe(s);
    }

    /** A published grade can be corrected; the student sees the correction at once and the audit log keeps both. */
    @Transactional
    public SubmissionDetail grade(CurrentUser user, UUID id, GradeRequest request) {
        UUID assignmentId = submissions.findAssignmentId(id, user.orgId()).orElseThrow(GradingService::notFound);
        Assignment a;
        try {
            a = assignments.lock(user, assignmentId);
        } catch (NotFoundException ex) {
            throw notFound(); // the caller asked for a submission, not for an assignment
        }
        Submission s = submissions.findByIdAndOrgId(id, user.orgId()).orElseThrow(GradingService::notFound);
        if (s.getAttemptNo() != request.attemptNo()) {
            throw ApiException.conflict("SUBMISSION_CHANGED", "The student handed in again; read the new work first");
        }
        if (request.score().compareTo(BigDecimal.valueOf(a.getMaxScore())) > 0) {
            throw ApiException.badRequest("SCORE_ABOVE_MAX", "The score is higher than the maximum");
        }
        Map<String, ?> before = s.getScore() == null ? null : snapshot(s);
        s.grade(request.score().setScale(2, RoundingMode.UNNECESSARY),
                AssignmentService.blankToNull(request.feedback()), user.userId());
        Map<String, ?> after = snapshot(s);
        if (!after.equals(before)) {
            audit.record(user, user.orgId(), "WORK_GRADED", "submission", id, before, after);
        }
        return describe(s);
    }

    /** Shows every grade of the assignment that is still hidden to its student. */
    @Transactional
    public AssignmentDetail publish(CurrentUser user, UUID assignmentId) {
        Assignment a = assignments.lock(user, assignmentId);
        List<Submission> hidden = submissions.findByOrgIdAndAssignmentId(user.orgId(), assignmentId).stream()
                .filter(s -> s.getScore() != null && s.getGradePublishedAt() == null).toList();
        if (hidden.isEmpty()) {
            throw ApiException.conflict("NOTHING_TO_PUBLISH", "No new grades to publish");
        }
        hidden.forEach(Submission::publishGrade);
        audit.record(user, user.orgId(), "GRADES_PUBLISHED", "assignment", assignmentId, null,
                Map.of("title", a.getTitle(), "grades", hidden.size()));
        return assignments.describe(a);
    }

    private SubmissionDetail describe(Submission s) {
        Assignment a = s.getAssignment();
        Student student = s.getEnrollment().getStudent();
        return new SubmissionDetail(s.getId(), a.getId(), a.getTitle(), a.getMaxScore(), a.getStudyClass().getName(),
                student.getId(), student.getCode(), student.getFullName(), s.getAttemptNo(), s.getSubmittedAt(),
                s.getMinutesLate(), s.getContent(), files.of(a.getOrgId(), s.getId()), s.getScore(), s.getFeedback(),
                s.getGradedBy() == null ? null : users.findById(s.getGradedBy()).map(User::getFullName).orElse(null),
                s.getGradedAt(), s.getGradePublishedAt() != null);
    }

    private static Map<String, ?> snapshot(Submission s) {
        return Map.of("assignment", s.getAssignment().getTitle(),
                "studentName", s.getEnrollment().getStudent().getFullName(), "score", s.getScore().toPlainString(),
                "feedback", String.valueOf(s.getFeedback()), "published", s.getGradePublishedAt() != null);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Submission not found");
    }
}
