package com.company.documents.exception;

import com.company.documents.entity.enums.DocumentStatus;

/**
 * Raised when an operation would move a document between two states the lifecycle forbids &mdash; editing
 * a verified document, verifying a deleted one, restoring a live one.
 *
 * <p>Maps to {@code 409 Conflict} rather than {@code 400 Bad Request}: the request itself is well formed,
 * it is the current state of the resource that makes it inapplicable. A client that re-reads the document
 * will understand why, which is exactly the distinction the two status codes carry.</p>
 */
public class InvalidStatusTransitionException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "INVALID_STATUS_TRANSITION";

    private final DocumentStatus from;
    private final DocumentStatus to;

    public InvalidStatusTransitionException(String message, DocumentStatus from, DocumentStatus to) {
        super(message);
        this.from = from;
        this.to = to;
    }

    /**
     * @param documentId document that was addressed
     * @param from       current state
     * @param to         requested state
     * @return exception naming both states and the permitted alternatives
     */
    public static InvalidStatusTransitionException of(String documentId, DocumentStatus from,
                                                     DocumentStatus to) {
        return new InvalidStatusTransitionException(
                "Document " + documentId + " is " + from + " and cannot become " + to
                        + ". Permitted transitions from " + from + ": " + from.allowedTargets(),
                from, to);
    }

    /**
     * @param documentId document that was addressed
     * @param from       current state
     * @return exception describing an attempt to modify a non-editable document
     */
    public static InvalidStatusTransitionException notEditable(String documentId, DocumentStatus from) {
        return new InvalidStatusTransitionException(
                "Document " + documentId + " is " + from + " and its content is locked."
                        + " Only a DRAFT document may be modified.",
                from, from);
    }

    /**
     * @return the state the document was in
     */
    public DocumentStatus getFrom() {
        return from;
    }

    /**
     * @return the state that was requested
     */
    public DocumentStatus getTo() {
        return to;
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
