package com.company.documents.exception;

/**
 * Raised when a caller submits a change based on a revision that is no longer current &mdash; the lost
 * update this service refuses to perform.
 *
 * <p>Maps to {@code 409 Conflict}, and reports both revisions so the client can offer a meaningful
 * "reload and re-apply" rather than a bare failure.</p>
 *
 * <p>Named for the cause rather than the mechanism: the same exception covers a client-supplied
 * {@code expectedVersion} mismatch detected up front and a {@link javax.persistence.OptimisticLockException}
 * surfacing from the database when two requests race past that check simultaneously. Both are the same
 * event from the caller's point of view, and both deserve the same remedy.</p>
 */
public class StaleVersionException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "VERSION_CONFLICT";

    private final Long expectedVersion;
    private final Long actualVersion;

    public StaleVersionException(String message, Long expectedVersion, Long actualVersion) {
        super(message);
        this.expectedVersion = expectedVersion;
        this.actualVersion = actualVersion;
    }

    public StaleVersionException(String message, Throwable cause) {
        super(message, cause);
        this.expectedVersion = null;
        this.actualVersion = null;
    }

    /**
     * @param resource identifier of the contended resource
     * @param expected revision the client believed was current
     * @param actual   revision that is current
     * @return exception naming both revisions
     */
    public static StaleVersionException of(String resource, Long expected, Long actual) {
        return new StaleVersionException(
                "Resource " + resource + " has moved on: expected version " + expected
                        + " but the current version is " + actual
                        + ". Re-read the resource and re-apply the change.",
                expected, actual);
    }

    /**
     * @return revision the client believed was current; {@code null} when the conflict surfaced from the
     *         database rather than from an up-front check
     */
    public Long getExpectedVersion() {
        return expectedVersion;
    }

    /**
     * @return revision that is actually current; {@code null} when unknown
     */
    public Long getActualVersion() {
        return actualVersion;
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
