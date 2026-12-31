package com.tutorhub.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;

/** Standard error body returned by every endpoint. {@code details} is only present for codes that document it. */
public record ApiError(
        int status,
        String code,
        String message,
        String path,
        OffsetDateTime timestamp,
        List<FieldViolation> errors,
        @JsonInclude(JsonInclude.Include.NON_NULL) Object details) {

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(status, code, message, path, OffsetDateTime.now(), List.of(), null);
    }

    public record FieldViolation(String field, String message) {
    }
}
