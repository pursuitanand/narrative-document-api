package com.company.documents.exception;

/**
 * Raised when an addressed resource does not exist, or exists in a state that makes it invisible to the
 * caller (a soft-deleted document read through a normal read path).
 *
 * <p>Maps to {@code 404 Not Found}. The static factories exist so that every "not found" message in the
 * service is phrased identically &mdash; a caller parsing logs should not have to recognise five
 * variations of the same sentence.</p>
 */
public class ResourceNotFoundException extends NdsException {

    private static final long serialVersionUID = 1L;

    /** Machine-readable code for this failure. */
    public static final String ERROR_CODE = "RESOURCE_NOT_FOUND";

    public ResourceNotFoundException(String message) {
        super(message);
    }

    /**
     * @param documentType business key that was not found
     * @return exception describing an unknown document type
     */
    public static ResourceNotFoundException documentType(String documentType) {
        return new ResourceNotFoundException("No document metadata registered for type " + documentType);
    }

    /**
     * @param id surrogate key that was not found
     * @return exception describing an unknown metadata row
     */
    public static ResourceNotFoundException metadataId(Long id) {
        return new ResourceNotFoundException("No document metadata found with id " + id);
    }

    /**
     * @param documentId identifier that was not found
     * @return exception describing an unknown or deleted narrative document
     */
    public static ResourceNotFoundException document(String documentId) {
        return new ResourceNotFoundException("No narrative document found with id " + documentId);
    }

    /**
     * @param documentId document whose history was queried
     * @param revision   revision that has no recorded entry
     * @return exception describing an unknown revision
     */
    public static ResourceNotFoundException revision(String documentId, long revision) {
        return new ResourceNotFoundException(
                "Document " + documentId + " has no recorded revision " + revision);
    }

    @Override
    public String getErrorCode() {
        return ERROR_CODE;
    }
}
