package com.company.documents.service;

/**
 * Receipt returned by a storage adapter after a successful write.
 *
 * <p>Carries what the document header needs to record about the write, and nothing about the payload
 * itself: the location it was written to, a fingerprint proving what was written, and its size. The header
 * can therefore describe its content &mdash; and detect a no-op update &mdash; without ever loading it.</p>
 */
public final class StoredPayload {

    private final StorageLocation location;
    private final String contentHash;
    private final int sizeBytes;

    /**
     * @param location    where the payload was written
     * @param contentHash SHA-256 of the written payload
     * @param sizeBytes   size of the written payload in bytes
     */
    public StoredPayload(StorageLocation location, String contentHash, int sizeBytes) {
        this.location = location;
        this.contentHash = contentHash;
        this.sizeBytes = sizeBytes;
    }

    /**
     * @return address the payload was written to; pass this back to load or delete it
     */
    public StorageLocation getLocation() {
        return location;
    }

    /**
     * @return SHA-256 hex digest of the written payload
     */
    public String getContentHash() {
        return contentHash;
    }

    /**
     * @return size of the written payload in bytes
     */
    public int getSizeBytes() {
        return sizeBytes;
    }

    @Override
    public String toString() {
        return "StoredPayload{location=" + location + ", contentHash=" + contentHash
                + ", sizeBytes=" + sizeBytes + '}';
    }
}
