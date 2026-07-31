package com.company.documents.dto.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Singular;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The single error shape returned by every failing endpoint, produced only by
 * {@code GlobalExceptionHandler}.
 *
 * <pre>
 * {
 *   "timestamp": "2026-07-29T22:12:55.379",
 *   "status": 400,
 *   "error": "Validation Error",
 *   "errorCode": "VALIDATION_FAILED",
 *   "message": "2 fields are invalid",
 *   "path": "/api/documents",
 *   "fieldErrors": [ { "field": "patientId", "message": "patientId is required" } ]
 * }
 * </pre>
 *
 * <p>{@link #errorCode} exists alongside the human-readable {@link #message} so clients can branch on a
 * stable token instead of pattern-matching prose that will be reworded. Messages never carry narrative
 * content: they name the field that failed, not the value that failed.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "The single error shape returned by every failing endpoint. Branch on `errorCode`, which is"
                    + " stable, rather than on `message`, which is prose and will be reworded.")
public class ApiErrorResponse {

    /** When the failure was rendered. */
    @Schema(description = "When the failure was rendered", example = "2026-07-29T22:12:55.379")
    private LocalDateTime timestamp;

    /** HTTP status code, repeated in the body for clients that only log the payload. */
    @Schema(description = "HTTP status code, repeated in the body for clients that only log the payload",
            example = "400")
    private int status;

    /** HTTP reason phrase, for example {@code Bad Request}. */
    @Schema(description = "HTTP reason phrase", example = "Bad Request")
    private String error;

    /** Stable machine-readable token, from {@link com.company.documents.exception.NdsException#getErrorCode()}. */
    @Schema(description = "Stable machine-readable token. This is the field to branch on.",
            example = "VALIDATION_FAILED")
    private String errorCode;

    /** Human-readable summary, safe to display and safe to log. */
    @Schema(description = "Human-readable summary, safe to display and safe to log. Never carries narrative"
                        + " content: messages name the field that failed, not the value that failed.",
            example = "2 fields are invalid")
    private String message;

    /** Request path that failed. */
    @Schema(description = "Request path that failed", example = "/api/documents")
    private String path;

    /**
     * Correlation token, present only on {@code 5xx} responses.
     *
     * <p>An unexpected failure returns a deliberately vague message, because its real detail can name internal classes,
     * SQL or file paths. The token is logged alongside the full stack trace, so a user can quote eight characters and an
     * operator can find the exact occurrence &mdash; without the response itself having to describe the fault.</p>
     */
    @Schema(description = "Correlation token, present only on 5xx responses. It is logged alongside the full stack"
                        + " trace, so quoting these eight characters lets an operator find the exact occurrence"
                        + " without the response itself having to describe the fault.",
            example = "a3f91c2e")
    private String reference;

    /**
     * Per-field detail for validation failures; absent for every other kind of error.
     *
     * <p>{@code NON_EMPTY} rather than inheriting the class-level {@code NON_NULL}: Lombok's {@code @Singular} builder
     * initialises this to an empty list, not {@code null}, so {@code NON_NULL} alone would emit
     * {@code "fieldErrors": []} on every non-validation error and invite clients to treat an empty array as meaningful.
     * </p>
     */
    @Singular
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @Schema(description = "Per-field detail for validation failures; absent for every other kind of error")
    private List<FieldErrorDetail> fieldErrors;

    /**
     * One rejected field of a validation failure.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "One rejected field of a validation failure")
    public static class FieldErrorDetail {

        /** Path of the rejected field, including nesting, for example {@code preFill.input.className}. */
        @Schema(description = "Path of the rejected field, including nesting", example = "preFill.input.className")
        private String field;

        /** Why it was rejected. Never echoes the rejected value. */
        @Schema(description = "Why it was rejected. Never echoes the rejected value.",
                example = "patientId is required")
        private String message;
    }
}
