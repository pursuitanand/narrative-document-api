package com.company.documents.service;

import com.company.documents.exception.DocumentStorageException;

/**
 * The seam between the domain and wherever narrative content physically lives.
 *
 * <h2>Purpose</h2>
 * <p>This is the interface that makes "replace database JSON storage with Azure Blob Storage or S3 without
 * changing controllers or business logic" true rather than aspirational. Everything above it deals in
 * document identifiers and JSON text; only the implementation knows about tables, buckets, containers or
 * keys. {@code DatabaseDocumentStorageService} is the implementation today and owns
 * {@code document_payload} exclusively.</p>
 *
 * <h2>Contract</h2>
 * <p>Implementations must be:</p>
 * <ul>
 *     <li><b>Transaction-participating.</b> A store that cannot be rolled back with the surrounding
 *         database transaction breaks the guarantee that a document header, its payload and its audit entry
 *         are written together or not at all. A remote-store adapter that cannot join the transaction has to
 *         compensate explicitly &mdash; write-then-confirm, with orphan reclamation &mdash; not pretend.</li>
 *     <li><b>Idempotent per location.</b> Storing twice to the same {@link StorageLocation} leaves the last
 *         payload written, never a duplicate.</li>
 *     <li><b>Content-agnostic.</b> The payload is opaque text. Validation happens above this layer; an
 *         adapter that inspected content would duplicate rules it cannot see the configuration for.</li>
 *     <li><b>Silent about content.</b> Implementations must never log a payload, in whole or in part.</li>
 * </ul>
 *
 * <p>Note the deliberate asymmetry with a naive {@code save(documentId, json)} signature: a first write has
 * no handle yet and asks the adapter to mint one, while a rewrite must land on the existing handle so the
 * header keeps pointing at live content. {@link #store} and {@link #replace} name those two cases instead of
 * hiding them behind a nullable argument.</p>
 */
public interface DocumentStorageService {

    /**
     * Writes a payload for the first time, minting a handle for it.
     *
     * @param documentId    owning document, used by the adapter to relate payloads back to documents
     * @param storageTarget logical destination taken from the document's header
     * @param payloadJson   payload text; must be well-formed JSON, verified by the caller
     * @return receipt describing where the payload landed
     * @throws DocumentStorageException when the target is unsupported or the write fails
     */
    StoredPayload store(String documentId, String storageTarget, String payloadJson);

    /**
     * Overwrites the payload at an existing location.
     *
     * @param location    address returned by a previous {@link #store}
     * @param payloadJson replacement payload text; must be well-formed JSON
     * @return receipt describing the new content at the same location
     * @throws DocumentStorageException when the location is unknown or the write fails
     */
    StoredPayload replace(StorageLocation location, String payloadJson);

    /**
     * Reads a payload.
     *
     * @param location address of the payload
     * @return the payload text, exactly as written
     * @throws DocumentStorageException when the header references a payload storage does not hold, which is
     *         a data-integrity fault rather than a "not found" the caller can act on
     */
    String load(StorageLocation location);

    /**
     * Removes a payload permanently.
     *
     * <p>Not called by ordinary document deletion, which is a status change: the payload stays put and the
     * document remains restorable. This exists for data-retention tooling, and for rolling back a failed
     * creation in an adapter that cannot participate in the transaction.</p>
     *
     * @param location address of the payload; a location that does not exist is not an error
     */
    void delete(StorageLocation location);

    /**
     * Reports whether this adapter handles a destination.
     *
     * <p>Unused while one adapter serves every target, and present deliberately: it is the routing predicate
     * a future dispatcher needs, and declaring it now means adding a second adapter does not change this
     * interface &mdash; which is the whole point of having it.</p>
     *
     * @param storageTarget logical destination to test
     * @return {@code true} when this adapter can serve the destination
     */
    boolean supports(String storageTarget);
}
