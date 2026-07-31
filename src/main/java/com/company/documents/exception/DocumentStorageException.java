package com.company.documents.exception;

/**
 * Raised when the storage adapter cannot complete a read or write.
 *
 * <p>Maps to {@code 500 Internal Server Error} for a write failure and {@code 502 Bad Gateway} for a
 * remote-store failure once one exists. It is a distinct type precisely so that the day database storage
 * is replaced by an object store, the failure mode has a name that already flows through the handler,
 * the logs and any alerting built on the error code &mdash; rather than arriving as an unrecognised
 * {@code RuntimeException}.</p>
 *
 * <p>Messages name the storage location, never the payload.</p>
 */
public class DocumentStorageException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "STORAGE_FAILURE";

    public DocumentStorageException(String message) {
        super(message);
    }

    public DocumentStorageException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * @param storageTarget destination that has no adapter
     * @return exception describing an unroutable storage target
     */
    public static DocumentStorageException unsupportedTarget(String storageTarget) {
        return new DocumentStorageException(
                "No storage adapter is configured for target " + storageTarget);
    }

    /**
     * @param storageRef handle that could not be resolved
     * @return exception describing a payload that the header references but storage does not hold
     */
    public static DocumentStorageException payloadMissing(String storageRef) {
        return new DocumentStorageException(
                "Stored payload " + storageRef + " is referenced by a document but is absent from storage");
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
