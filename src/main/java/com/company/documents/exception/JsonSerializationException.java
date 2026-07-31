package com.company.documents.exception;

/**
 * Raised when a JSON payload cannot be read or written.
 *
 * <p>Deliberately carries no fragment of the offending document: the message is logged and returned to
 * the client, and narrative content must never reach either. Only the target type and the underlying
 * parser message are reported.</p>
 */
public class JsonSerializationException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "JSON_PROCESSING_FAILED";

    public JsonSerializationException(String message, Throwable cause) {
        super(message, cause);
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
