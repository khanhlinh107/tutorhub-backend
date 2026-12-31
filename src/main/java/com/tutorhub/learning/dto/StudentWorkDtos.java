package com.tutorhub.learning.dto;

import com.tutorhub.file.dto.FileResponse;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** What a student and the parents see: never a draft, and a grade only after it was published. */
public final class StudentWorkDtos {

    private StudentWorkDtos() {
    }

    public enum WorkState {
        /** Nothing handed in yet; still possible, also after the deadline. */
        TODO,
        /** Nothing handed in and no longer possible. */
        MISSED,
        /** Handed in; no published grade. */
        SUBMITTED,
        GRADED
    }

    /**
     * @param files number of attached files
     * @param submittedAt null when nothing was handed in
     * @param score null until the grade is published, like {@code gradedAt}, the time it was published
     */
    public record StudentAssignment(UUID id, UUID classId, String className, String subject, String title,
            LocalDateTime dueAt, boolean overdue, int maxScore, int files, WorkState state, Instant submittedAt,
            BigDecimal score, Instant gradedAt) {
    }

    /**
     * @param inClass false after leaving the class; its files are closed then and {@code files} is empty
     * @param canSubmit whether the caller may hand in work now, for the first time or again
     * @param work null when nothing was handed in
     */
    public record StudentAssignmentDetail(UUID id, UUID classId, String className, String subject, String title,
            String description, LocalDateTime dueAt, boolean overdue, int maxScore, boolean allowResubmit,
            WorkState state, boolean inClass, List<FileResponse> files, boolean canSubmit, OwnWork work) {
    }

    /** {@code score}, {@code feedback} and {@code gradedBy} are null until the grade is published. */
    public record OwnWork(int attemptNo, Instant submittedAt, long minutesLate, String content,
            List<FileResponse> files, BigDecimal score, String feedback, String gradedBy) {
    }

    /**
     * A solution as text, files or both.
     *
     * @param fileIds the complete list of files, from POST /api/files or of the work this one replaces
     * @param previousAttempt the attempt the caller saw, 0 for none; 409 when there is a newer one, so work handed in
     *         on another device is not replaced unnoticed
     */
    public record SubmitRequest(@Size(max = 10000) String content,
            @NotNull @Size(max = 10) List<@NotNull UUID> fileIds, @NotNull @Min(0) Integer previousAttempt) {
    }
}
