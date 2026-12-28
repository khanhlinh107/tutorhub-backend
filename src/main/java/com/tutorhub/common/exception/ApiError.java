package com.tutorhub.common.exception;

import java.time.OffsetDateTime;
import java.util.List;

/** Standard error body returned by every endpoint. */
public record ApiError(
        int status,
        String code,
        String message,
        String path,
        OffsetDateTime timestamp,
        List<FieldViolation> errors) {

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(status, code, message, path, OffsetDateTime.now(), List.of());
    }

    public record FieldViolation(String field, String message) {
    }
}
