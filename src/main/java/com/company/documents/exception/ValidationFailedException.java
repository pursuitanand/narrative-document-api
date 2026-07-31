package com.company.documents.exception;

import com.company.documents.validation.ValidationFailure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Raised when configured, metadata-driven validation rejects a payload or a configuration.
 *
 * <p>Maps to {@code 400 Bad Request}. Distinct from Bean Validation failures, which Spring raises as
 * {@code MethodArgumentNotValidException} before any business code runs: this one reports rules that live
 * in the database, per document type. Both are rendered into the same wire shape by
 * {@code GlobalExceptionHandler} so a client sees one error format regardless of which layer objected.</p>
 *
 * <p>Collects <em>every</em> failure rather than aborting on the first. A clinician correcting one field
 * at a time through five round trips is a worse experience than being told all five at once, and the
 * validation pass costs the same either way.</p>
 */
public class ValidationFailedException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "VALIDATION_FAILED";

    private final List<ValidationFailure> failures;

    /**
     * @param message  summary safe to log and display
     * @param failures individual field failures; copied defensively
     */
    public ValidationFailedException(String message, List<ValidationFailure> failures) {
        super(message);
        this.failures = failures == null
                ? Collections.<ValidationFailure>emptyList()
                : Collections.unmodifiableList(new ArrayList<ValidationFailure>(failures));
    }

    /**
     * @param failures individual field failures, must not be empty
     * @return exception whose summary states how many fields were rejected, without naming their values
     */
    public static ValidationFailedException of(List<ValidationFailure> failures) {
        int count = failures == null ? 0 : failures.size();
        return new ValidationFailedException(
                count == 1 ? "1 field is invalid" : count + " fields are invalid", failures);
    }

    /**
     * @param field   path of the single rejected field
     * @param message why it was rejected
     * @return exception describing one failure
     */
    public static ValidationFailedException single(String field, String message) {
        List<ValidationFailure> failures = new ArrayList<ValidationFailure>(1);
        failures.add(new ValidationFailure(field, message));
        return new ValidationFailedException(message, failures);
    }

    /**
     * @return the individual failures; immutable, never {@code null}
     */
    public List<ValidationFailure> getFailures() {
        return failures;
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
