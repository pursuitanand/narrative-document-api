package com.company.documents.exception;

/**
 * Raised when the configured pre-fill provider cannot supply initial content.
 *
 * <p>Maps to {@code 502 Bad Gateway}: the failure belongs to an upstream service, and reporting it as a
 * {@code 500} would send an operator hunting through this service's logs for a fault that is not here.</p>
 *
 * <p>A pre-fill failure never leaves a half-created document behind: creation is one transaction, and the
 * provider is called before anything is persisted.</p>
 */
public class PreFillException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "PREFILL_FAILED";

    public PreFillException(String message) {
        super(message);
    }

    public PreFillException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param documentType type whose configuration lacks a provider
     * @return exception describing a pre-fill request for a type that has none configured
     */
    public static PreFillException notConfigured(String documentType) {
        return new PreFillException("Document type " + documentType
                + " has no pre-fill provider configured; supply the payload explicitly");
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
