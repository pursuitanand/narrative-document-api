package com.company.documents.exception;

import com.company.documents.dto.common.ApiErrorResponse;
import com.company.documents.validation.ValidationFailure;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Turns every failure into one {@link ApiErrorResponse}. The only place in the service that does.
 *
 * <h2>Why it extends {@link ResponseEntityExceptionHandler}</h2>
 * <p>Spring MVC raises around fifteen exceptions of its own &mdash; unsupported method, unreadable body, missing
 * parameter, type mismatch, unacceptable media type, no handler &mdash; each with a correct HTTP status that Spring
 * already knows. Enumerating them by hand means researching fifteen status codes and then silently getting the wrong one
 * for whichever was overlooked. Extending the base handler inherits every mapping, and overriding
 * {@link #handleExceptionInternal} replaces Spring's empty body with ours. The result is that a request with a bad
 * {@code Accept} header returns {@code 406} in our error shape without a line of code naming it.</p>
 *
 * <p>Domain exceptions are then mapped explicitly below, because their status codes are business decisions rather than
 * protocol facts.</p>
 *
 * <h2>Logging policy</h2>
 * <ul>
 *     <li><b>4xx</b> &mdash; WARN with the reason. The caller made a mistake; there is nothing to debug here, but a spike
 *         is worth seeing.</li>
 *     <li><b>5xx</b> &mdash; ERROR with the full stack trace and a correlation token that also goes to the client.</li>
 * </ul>
 * <p>No handler logs a request body, a payload or a rejected field value. Validation messages name the field and the
 * constraint only, so this log never becomes a second, unaudited copy of clinical content.</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String CODE_VALIDATION_FAILED = "VALIDATION_FAILED";
    private static final String CODE_MALFORMED_REQUEST = "MALFORMED_REQUEST";
    private static final String CODE_INTERNAL = "INTERNAL_ERROR";

    // ---------------------------------------------------------------------------------------------
    // Domain failures: status codes chosen for business meaning
    // ---------------------------------------------------------------------------------------------

    /**
     * Unknown or invisible resource.
     *
     * <p>A soft-deleted document is reported here too. Distinguishing "deleted" from "never existed" in the response
     * would let a caller probe which identifiers were once real documents.</p>
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException ex, WebRequest request) {
        return clientError(HttpStatus.NOT_FOUND, ex.getErrorCode(), ex.getMessage(), null, request);
    }

    /**
     * A change built on a revision that is no longer current.
     *
     * <p>{@code 409}, not {@code 400}: the request is well formed and would have been valid a moment ago. The client's
     * remedy is to re-read and re-apply, which is what {@code 409} tells it.</p>
     */
    @ExceptionHandler(StaleVersionException.class)
    public ResponseEntity<ApiErrorResponse> handleStaleVersion(StaleVersionException ex, WebRequest request) {
        return clientError(HttpStatus.CONFLICT, ex.getErrorCode(), ex.getMessage(), null, request);
    }

    /**
     * An operation the document's current state forbids.
     *
     * <p>{@code 409} for the same reason: editing a verified document is not a malformed request, it is a request that
     * the resource's state makes inapplicable.</p>
     */
    @ExceptionHandler(InvalidStatusTransitionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidTransition(InvalidStatusTransitionException ex,
                                                                    WebRequest request) {
        return clientError(HttpStatus.CONFLICT, ex.getErrorCode(), ex.getMessage(), null, request);
    }

    /** A create that would violate a uniqueness rule. */
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicate(DuplicateResourceException ex, WebRequest request) {
        return clientError(HttpStatus.CONFLICT, ex.getErrorCode(), ex.getMessage(), null, request);
    }

    /**
     * Metadata-driven validation failure, carrying every rejected field.
     *
     * <p>Rendered into the same {@code fieldErrors} array as Bean Validation failures, so a client has one code path for
     * "something about my input was wrong" regardless of which layer objected.</p>
     */
    @ExceptionHandler(ValidationFailedException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationFailed(ValidationFailedException ex,
                                                                   WebRequest request) {
        List<ApiErrorResponse.FieldErrorDetail> fieldErrors =
                new ArrayList<ApiErrorResponse.FieldErrorDetail>(ex.getFailures().size());
        for (ValidationFailure failure : ex.getFailures()) {
            fieldErrors.add(ApiErrorResponse.FieldErrorDetail.builder()
                    .field(failure.getField())
                    .message(failure.getMessage())
                    .build());
        }
        return clientError(HttpStatus.BAD_REQUEST, ex.getErrorCode(), ex.getMessage(), fieldErrors, request);
    }

    /**
     * The configured pre-fill provider could not supply content.
     *
     * <p>{@code 502}, because the fault belongs to an upstream service. Reporting it as {@code 500} would send an
     * operator hunting through this service's logs for a problem that is not in them.</p>
     */
    @ExceptionHandler(PreFillException.class)
    public ResponseEntity<ApiErrorResponse> handlePreFill(PreFillException ex, WebRequest request) {
        String reference = newReference();
        log.error("[{}] Pre-fill failed for {}", reference, pathOf(request), ex);
        return build(HttpStatus.BAD_GATEWAY, ex.getErrorCode(), ex.getMessage(), null, request, reference);
    }

    /**
     * Storage could not complete a read or write.
     *
     * <p>{@code 500}: the caller did nothing wrong and cannot fix it. The commonest cause &mdash; a document header
     * referencing a payload storage does not hold &mdash; is a data-integrity fault that needs an operator, which is why
     * the stack trace and a correlation token are logged.</p>
     */
    @ExceptionHandler(DocumentStorageException.class)
    public ResponseEntity<ApiErrorResponse> handleStorage(DocumentStorageException ex, WebRequest request) {
        String reference = newReference();
        log.error("[{}] Storage failure on {}", reference, pathOf(request), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getErrorCode(),
                "The document store could not complete this operation.", null, request, reference);
    }

    /**
     * JSON that this service itself wrote could not be read back.
     *
     * <p>{@code 500}, which may look surprising for a JSON error. A <em>client's</em> malformed JSON never reaches
     * business code: Spring rejects it as {@code HttpMessageNotReadableException} while binding the request. So by the
     * time this type is thrown, the unreadable JSON came from the database &mdash; a stored payload or audit snapshot
     * altered outside this service. That is an integrity fault, not a client error.</p>
     */
    @ExceptionHandler(JsonSerializationException.class)
    public ResponseEntity<ApiErrorResponse> handleJson(JsonSerializationException ex, WebRequest request) {
        String reference = newReference();
        log.error("[{}] Stored JSON could not be processed on {}", reference, pathOf(request), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getErrorCode(),
                "Stored document content could not be processed.", null, request, reference);
    }

    /**
     * Any future {@link NdsException} that has no handler of its own.
     *
     * <p>A safety net with a purpose: a new domain exception added later still returns the correct error shape and its
     * own error code, rather than falling through to the generic handler and losing both.</p>
     */
    @ExceptionHandler(NdsException.class)
    public ResponseEntity<ApiErrorResponse> handleUnmappedDomain(NdsException ex, WebRequest request) {
        String reference = newReference();
        log.error("[{}] Unmapped domain exception {} on {}",
                reference, ex.getClass().getSimpleName(), pathOf(request), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getErrorCode(), ex.getMessage(), null, request, reference);
    }

    // ---------------------------------------------------------------------------------------------
    // Framework failures Spring does not map for us
    // ---------------------------------------------------------------------------------------------

    /**
     * Constraint violations on method parameters, raised by {@code @Validated} on a controller.
     *
     * <p>Not covered by {@link ResponseEntityExceptionHandler}, and easy to miss precisely because the more familiar
     * {@code @Valid}-on-a-body case is covered. Without this, a negative revision in
     * {@code /versions/{revision}} would return {@code 500} instead of {@code 400}.</p>
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex,
                                                                      WebRequest request) {
        List<ApiErrorResponse.FieldErrorDetail> fieldErrors = new ArrayList<ApiErrorResponse.FieldErrorDetail>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            fieldErrors.add(ApiErrorResponse.FieldErrorDetail.builder()
                    .field(lastNodeOf(violation))
                    .message(violation.getMessage())
                    .build());
        }
        return clientError(HttpStatus.BAD_REQUEST, CODE_VALIDATION_FAILED,
                summarise(fieldErrors.size()), fieldErrors, request);
    }

    /**
     * Optimistic lock failures surfacing from the database.
     *
     * <p>Two requests can both pass the {@code expectedVersion} check and still collide inside the database. That is the
     * same event as a stale version from the caller's point of view, so it gets the same {@code 409} and the same
     * remedy rather than an unexplained {@code 500}.</p>
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleOptimisticLock(OptimisticLockingFailureException ex,
                                                                 WebRequest request) {
        log.warn("Concurrent modification on {}: {}", pathOf(request), ex.getClass().getSimpleName());
        return clientError(HttpStatus.CONFLICT, StaleVersionException.ERROR_CODE,
                "The resource was modified concurrently. Re-read it and re-apply the change.", null, request);
    }

    /**
     * Database constraint violations that no service check translated first.
     *
     * <p>{@code 409}, and deliberately vague: the underlying message names tables, columns and constraints, which is
     * useful in a log and inappropriate in a response.</p>
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
                                                                WebRequest request) {
        String reference = newReference();
        log.error("[{}] Data integrity violation on {}", reference, pathOf(request), ex);
        return build(HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION",
                "The request conflicts with existing data.", null, request, reference);
    }

    /**
     * Anything not otherwise handled.
     *
     * <p>Returns a fixed, uninformative message on purpose. An unexpected exception's own message can carry class names,
     * SQL fragments or file paths; the correlation token gives an operator the exact log entry without any of that
     * appearing in the response.</p>
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, WebRequest request) {
        String reference = newReference();
        log.error("[{}] Unhandled {} on {}", reference, ex.getClass().getName(), pathOf(request), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, CODE_INTERNAL,
                "An unexpected error occurred. Quote reference " + reference + " when reporting it.",
                null, request, reference);
    }

    // ---------------------------------------------------------------------------------------------
    // Overrides that give Spring's own exceptions our error shape
    // ---------------------------------------------------------------------------------------------

    /**
     * Bean Validation failure on a request body.
     *
     * <p>Overridden only to attach per-field detail; the {@code 400} comes from the base class.</p>
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatus status,
                                                                  WebRequest request) {
        return validationResponse(ex, headers, status, request);
    }

    /**
     * Bean Validation failure on query-string binding, as used by the search criteria.
     *
     * <p>Kept as its own override even though {@link MethodArgumentNotValidException} extends
     * {@link BindException} in Spring 5.3, because that relationship is an implementation detail of the framework
     * version. Handling both explicitly means an upgrade that separates them cannot silently drop query-parameter
     * validation.</p>
     */
    @Override
    protected ResponseEntity<Object> handleBindException(BindException ex,
                                                         HttpHeaders headers,
                                                         HttpStatus status,
                                                         WebRequest request) {
        return validationResponse(ex, headers, status, request);
    }

    /**
     * Every Spring MVC exception, including the ones this class never names, funnels through here.
     *
     * <p>Spring passes an empty body; this replaces it with an {@link ApiErrorResponse} carrying the status the base
     * class already determined. That is what makes the error shape uniform without enumerating the framework's whole
     * exception hierarchy.</p>
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex,
                                                             Object body,
                                                             HttpHeaders headers,
                                                             HttpStatus status,
                                                             WebRequest request) {
        if (status.is5xxServerError()) {
            String reference = newReference();
            log.error("[{}] {} on {}", reference, ex.getClass().getSimpleName(), pathOf(request), ex);
            return new ResponseEntity<Object>(
                    errorBody(status, codeFor(status), "An unexpected error occurred. Quote reference "
                            + reference + " when reporting it.", null, request, reference),
                    jsonHeaders(headers), status);
        }

        log.warn("{} on {}: {}", status.value(), pathOf(request), ex.getClass().getSimpleName());
        return new ResponseEntity<Object>(
                errorBody(status, codeFor(status), messageFor(ex, status), null, request, null),
                jsonHeaders(headers), status);
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private ResponseEntity<Object> validationResponse(BindException ex, HttpHeaders headers,
                                                      HttpStatus status, WebRequest request) {
        List<ApiErrorResponse.FieldErrorDetail> fieldErrors = new ArrayList<ApiErrorResponse.FieldErrorDetail>();

        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(ApiErrorResponse.FieldErrorDetail.builder()
                    .field(fieldError.getField())
                    // Only the message. FieldError also carries the rejected value, and echoing that back would put
                    // caller-supplied content into a response and, via the log, into a log file.
                    .message(fieldError.getDefaultMessage())
                    .build());
        }

        // Cross-field rules such as "supply either payload or usePreFill" are object errors, not field errors, and are
        // lost entirely if only getFieldErrors() is read.
        for (ObjectError globalError : ex.getBindingResult().getGlobalErrors()) {
            fieldErrors.add(ApiErrorResponse.FieldErrorDetail.builder()
                    .field(globalError.getObjectName())
                    .message(globalError.getDefaultMessage())
                    .build());
        }

        log.warn("Validation failed on {}: {} field(s)", pathOf(request), fieldErrors.size());

        return new ResponseEntity<Object>(
                errorBody(status, CODE_VALIDATION_FAILED, summarise(fieldErrors.size()), fieldErrors, request, null),
                jsonHeaders(headers), status);
    }

    private ResponseEntity<ApiErrorResponse> clientError(HttpStatus status, String errorCode, String message,
                                                         List<ApiErrorResponse.FieldErrorDetail> fieldErrors,
                                                         WebRequest request) {
        log.warn("{} on {}: {}", status.value(), pathOf(request), message);
        return build(status, errorCode, message, fieldErrors, request, null);
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String errorCode, String message,
                                                   List<ApiErrorResponse.FieldErrorDetail> fieldErrors,
                                                   WebRequest request, String reference) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(errorBody(status, errorCode, message, fieldErrors, request, reference));
    }

    private ApiErrorResponse errorBody(HttpStatus status, String errorCode, String message,
                                       List<ApiErrorResponse.FieldErrorDetail> fieldErrors,
                                       WebRequest request, String reference) {
        ApiErrorResponse.ApiErrorResponseBuilder builder = ApiErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .errorCode(errorCode)
                .message(message)
                .path(pathOf(request))
                .reference(reference);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            builder.fieldErrors(fieldErrors);
        }
        return builder.build();
    }

    private HttpHeaders jsonHeaders(HttpHeaders headers) {
        HttpHeaders result = new HttpHeaders();
        if (headers != null) {
            result.putAll(headers);
        }
        result.setContentType(MediaType.APPLICATION_JSON);
        return result;
    }

    /**
     * @param status status the base handler chose
     * @return a machine-readable code derived from the status, so framework failures carry a stable token too
     *         ({@code 405} becomes {@code METHOD_NOT_ALLOWED})
     */
    private String codeFor(HttpStatus status) {
        if (status == HttpStatus.BAD_REQUEST) {
            return CODE_MALFORMED_REQUEST;
        }
        if (status.is5xxServerError()) {
            return CODE_INTERNAL;
        }
        return status.name();
    }

    /**
     * @return a message safe to return for a framework failure. The exception's own message can quote the offending
     *         request body, so it is used only for the narrow cases where it is known to be structural.
     */
    private String messageFor(Exception ex, HttpStatus status) {
        if (status == HttpStatus.BAD_REQUEST) {
            return "The request could not be read. Check that the body is valid JSON and that all parameters"
                    + " are of the expected type.";
        }
        if (status == HttpStatus.NOT_FOUND) {
            return "No endpoint matches this request.";
        }
        return status.getReasonPhrase();
    }

    /**
     * @param violation constraint violation
     * @return the final path node, so {@code getVersion.revision} is reported as {@code revision} &mdash; the name the
     *         caller actually used, not the method it bound to
     */
    private String lastNodeOf(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath() == null ? "" : violation.getPropertyPath().toString();
        int lastDot = path.lastIndexOf('.');
        return lastDot >= 0 && lastDot < path.length() - 1 ? path.substring(lastDot + 1) : path;
    }

    private String summarise(int count) {
        return count == 1 ? "1 field is invalid" : count + " fields are invalid";
    }

    private String pathOf(WebRequest request) {
        if (request instanceof ServletWebRequest) {
            return ((ServletWebRequest) request).getRequest().getRequestURI();
        }
        return request == null ? null : request.getDescription(false);
    }

    /**
     * @return a short, unambiguous token. Eight characters of a UUID is short enough to read down a phone and far more
     *         than enough to be unique within any log retention window.
     */
    private String newReference() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
