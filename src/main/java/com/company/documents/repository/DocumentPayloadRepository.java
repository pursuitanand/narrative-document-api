package com.company.documents.repository;

import com.company.documents.entity.DocumentPayload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence gateway for stored narrative payloads.
 *
 * <h2>Restricted use</h2>
 * <p>This repository is an implementation detail of
 * {@code com.company.documents.service.impl.DatabaseDocumentStorageService} and must not be injected
 * anywhere else. Every other layer reaches payloads through
 * {@code com.company.documents.service.DocumentStorageService}, which is what makes replacing database
 * storage with S3 or Azure Blob Storage a single-class change. A service or controller that injected this
 * type directly would silently re-couple the domain to the current storage technology.</p>
 */
@Repository
public interface DocumentPayloadRepository extends JpaRepository<DocumentPayload, String> {

    /**
     * Loads a payload by its storage handle.
     *
     * @param storageRef handle previously returned by the storage adapter
     * @return the payload, or empty when the handle is unknown
     */
    Optional<DocumentPayload> findByStorageRef(String storageRef);

    /**
     * Lists every payload belonging to a document.
     *
     * <p>Normally one row. Returns a list rather than an optional so that an orphaned or duplicated
     * payload is a condition the caller can detect and report, instead of an exception thrown from deep
     * inside the persistence layer.</p>
     *
     * @param documentId owning document
     * @return matching payloads; empty when none are stored
     */
    List<DocumentPayload> findByDocumentId(String documentId);

    /**
     * Removes every payload belonging to a document.
     *
     * <p>Physical removal, used only when a document is hard-deleted by retention tooling. Ordinary
     * document deletion is a status change and leaves the payload in place, because the audit trail
     * guarantees recovery.</p>
     *
     * @param documentId owning document
     * @return number of rows removed
     */
    long deleteByDocumentId(String documentId);
}
