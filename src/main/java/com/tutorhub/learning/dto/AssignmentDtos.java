package com.tutorhub.learning.dto;

import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.learning.entity.AssignmentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** For the owner and teachers. Deadlines are Vietnam local values, so clients never convert time zones. */
public final class AssignmentDtos {

    private AssignmentDtos() {
    }

    /** @param fileIds the complete list of attached files, from POST /api/files or already attached */
    public record AssignmentDetails(@NotBlank @Size(max = 200) String title, @Size(max = 5000) String description,
            @NotNull LocalDateTime dueAt, @NotNull @Min(1) @Max(100) Integer maxScore,
            @NotNull Boolean allowResubmit, @NotNull @Size(max = 10) List<@NotNull UUID> fileIds) {
    }

    /** @param status DRAFT or PUBLISHED */
    public record CreateAssignmentRequest(@NotNull @Valid AssignmentDetails details,
            @NotNull AssignmentStatus status) {
    }

    /** The details always change together; a missing part keeps its current value. */
    public record UpdateAssignmentRequest(@Valid AssignmentDetails details, AssignmentStatus status) {
    }

    /**
     * @param files number of attached files
     * @param expected students who should hand in work, and those who did
     * @param ungraded work without a score
     */
    public record AssignmentRow(UUID id, UUID classId, String className, String subject, String title,
            LocalDateTime dueAt, boolean overdue, int maxScore, AssignmentStatus status, int files, int expected,
            int submitted, int ungraded) {
    }

    /** One page of one status, with the number of assignments in every status. */
    public record AssignmentList(long drafts, long published, long closed, List<AssignmentRow> items, int page,
            int size, long total) {
    }

    /** Students are sorted by given name. */
    public record AssignmentDetail(UUID id, UUID classId, String className, String subject, String title,
            String description, LocalDateTime dueAt, boolean overdue, int maxScore, boolean allowResubmit,
            AssignmentStatus status, List<FileResponse> files, List<StudentWork> students) {
    }

    /** @param work null while the student has not handed in anything */
    public record StudentWork(UUID studentId, String code, String fullName, Work work) {
    }

    /** @param minutesLate 0 when on time */
    public record Work(UUID id, int attemptNo, Instant submittedAt, long minutesLate, BigDecimal score,
            boolean gradePublished) {
    }

    public record SubmissionDetail(UUID id, UUID assignmentId, String assignmentTitle, int maxScore, String className,
            UUID studentId, String studentCode, String studentName, int attemptNo, Instant submittedAt,
            long minutesLate, String content, List<FileResponse> files, BigDecimal score, String feedback,
            String gradedBy, Instant gradedAt, boolean gradePublished) {
    }

    /** @param attemptNo the attempt that was graded; 409 when the student handed in again meanwhile */
    public record GradeRequest(@NotNull Integer attemptNo,
            @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 2) BigDecimal score,
            @Size(max = 2000) String feedback) {
    }

    /** An assignment with work that nobody has graded yet. */
    public record WaitingWork(UUID assignmentId, String title, UUID classId, String className, long waiting) {
    }
}
