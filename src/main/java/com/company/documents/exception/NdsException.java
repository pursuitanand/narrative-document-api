package com.company.documents.exception;

/**
 * Base type for every failure this service raises deliberately.
 *
 * <p>A single root lets {@code GlobalExceptionHandler} distinguish "a business rule said no" from "an
 * unexpected defect", and lets callers catch the whole family when they need to. Unchecked by design:
 * these conditions are not recoverable at the call site, they are reported to the client.</p>
 */
public abstract class NdsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected NdsException(String message) {
        super(message);
    }

    protected NdsException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @return short, stable, machine-readable code for this failure, surfaced in the API error body
     *         so clients can branch on it without parsing messages
     */
    public abstract String getErrorCode();
}
