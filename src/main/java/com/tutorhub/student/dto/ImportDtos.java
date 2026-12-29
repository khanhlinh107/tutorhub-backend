package com.tutorhub.student.dto;

import java.util.List;

public final class ImportDtos {

    private ImportDtos() {
    }

    /**
     * {@code imported} is false for a preview and whenever there are errors: a file is imported completely
     * or not at all.
     */
    public record ImportResult(boolean imported, int students, int newGuardians, List<RowError> errors) {
    }

    /**
     * {@code row} is the row number shown in Excel and {@code column} the header text.
     * {@code detail} names what the value collides with, for example the other row or the existing student.
     */
    public record RowError(int row, String column, RowErrorCode code, String detail) {
    }

    public enum RowErrorCode {
        REQUIRED,
        INVALID_FORMAT,
        TOO_LONG,
        DATE_NOT_PAST,
        GUARDIAN_CONTACT_REQUIRED,
        /** The code is used by another row; {@code detail} is that row. */
        CODE_REPEATED,
        /** {@code detail} is the student who has the code. */
        CODE_TAKEN,
        /** Same name and date of birth as another row without an own code; {@code detail} is that row. */
        STUDENT_REPEATED,
        /** Same name and date of birth as an existing student; {@code detail} is that student's code. */
        STUDENT_EXISTS,
        /** The email belongs to a guardian with another name; {@code detail} is that name. */
        GUARDIAN_NAME_MISMATCH,
        GUARDIAN_ARCHIVED
    }
}
