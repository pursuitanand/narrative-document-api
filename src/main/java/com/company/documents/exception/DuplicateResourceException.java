package com.company.documents.exception;

/**
 * Raised when a create would violate a uniqueness rule.
 *
 * <p>Maps to {@code 409 Conflict}. Checked in the service <em>and</em> enforced by a unique constraint in
 * the schema: the service check produces a clear message for the ordinary case, the constraint catches
 * the race between two concurrent creates that the check cannot.</p>
 */
public class DuplicateResourceException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "DUPLICATE_RESOURCE";

    public DuplicateResourceException(String message) {
        super(message);
    }

    public DuplicateResourceException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param documentType business key that is already registered
     * @return exception describing a duplicate document type
     */
    public static DuplicateResourceException documentType(String documentType) {
        return new DuplicateResourceException("Document type " + documentType
                + " is already registered. A retired type must be restored, not re-created,"
                + " because existing documents reference it by name.");
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
