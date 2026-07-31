package com.company.documents.service;

import java.io.Serializable;

/**
 * Address of a stored narrative payload: <em>where</em> it lives plus <em>which</em> object it is.
 *
 * <h2>Why two parts rather than a document id</h2>
 * <p>Addressing a payload by document id alone would force every storage adapter to re-derive the
 * destination from the document's type, meaning each adapter would need to read metadata and would silently
 * break the moment a document type's storage target changed. Splitting the address makes the adapter a pure
 * function of its input:</p>
 * <ul>
 *     <li>{@code storageTarget} is the logical destination, copied from the document type's configuration
 *         onto the document at creation. The database adapter treats it as a table family; an object-store
 *         adapter would read it as a bucket or key prefix.</li>
 *     <li>{@code storageRef} is the handle the adapter itself minted for one payload.</li>
 * </ul>
 *
 * <p>Immutable value object with value semantics, so it is safe to use as a map key and cannot be mutated
 * by an adapter it was handed to.</p>
 */
public final class StorageLocation implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String storageTarget;
    private final String storageRef;

    /**
     * @param storageTarget logical destination, must not be {@code null} or blank
     * @param storageRef    adapter-assigned handle, must not be {@code null} or blank
     * @throws IllegalArgumentException when either part is absent
     */
    public StorageLocation(String storageTarget, String storageRef) {
        if (storageTarget == null || storageTarget.trim().isEmpty()) {
            throw new IllegalArgumentException("storageTarget is required");
        }
        if (storageRef == null || storageRef.trim().isEmpty()) {
            throw new IllegalArgumentException("storageRef is required");
        }
        this.storageTarget = storageTarget;
        this.storageRef = storageRef;
    }

    /**
     * @return logical destination, as configured on the document type
     */
    public String getStorageTarget() {
        return storageTarget;
    }

    /**
     * @return adapter-assigned handle for one payload
     */
    public String getStorageRef() {
        return storageRef;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof StorageLocation)) {
            return false;
        }
        StorageLocation that = (StorageLocation) other;
        return storageTarget.equals(that.storageTarget) && storageRef.equals(that.storageRef);
    }

    @Override
    public int hashCode() {
        return 31 * storageTarget.hashCode() + storageRef.hashCode();
    }

    @Override
    public String toString() {
        return storageTarget + "/" + storageRef;
    }
}
