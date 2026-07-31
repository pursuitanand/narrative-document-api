package com.company.documents.service.impl;

import com.company.documents.entity.DocumentPayload;
import com.company.documents.exception.DocumentStorageException;
import com.company.documents.repository.DocumentPayloadRepository;
import com.company.documents.service.DocumentStorageService;
import com.company.documents.service.StorageLocation;
import com.company.documents.service.StoredPayload;
import com.company.documents.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Database-backed narrative storage: the one class in the service that knows narratives live in a table.
 *
 * <p>Sole owner of {@code document_payload} and the only legitimate user of
 * {@link DocumentPayloadRepository}. Replacing this class with an S3 or Azure Blob adapter is the whole of that
 * migration &mdash; nothing above {@link DocumentStorageService} refers to a table, a column or a row.</p>
 *
 * <h2>Transaction propagation is MANDATORY, deliberately</h2>
 * <p>Writes here declare {@link Propagation#MANDATORY}, so calling one outside a transaction throws instead of
 * quietly committing on its own. That turns the interface's transaction-participation contract into something the
 * container enforces: a payload can never be written without the document header and audit entry that must
 * accompany it, because there is no code path that can write it alone.</p>
 *
 * <h2>Handles are deterministic</h2>
 * <p>{@code storageRef} is derived as {@code storageTarget/documentId} rather than randomly generated. Two
 * consequences, both wanted: storing the same document twice is idempotent rather than leaving a duplicate row, and
 * an operator holding a document id can locate its payload without a join. Callers must still treat the handle as
 * opaque &mdash; an object-store adapter would compose it entirely differently.</p>
 */
@Slf4j
@Service
public class DatabaseDocumentStorageService implements DocumentStorageService {

    /** Matches {@code document_payload.storage_ref} in the schema. */
    private static final int MAX_REF_LENGTH = 200;

    private final DocumentPayloadRepository payloadRepository;

    public DatabaseDocumentStorageService(DocumentPayloadRepository payloadRepository) {
        this.payloadRepository = payloadRepository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public StoredPayload store(String documentId, String storageTarget, String payloadJson) {
        StorageLocation location = new StorageLocation(storageTarget, buildRef(storageTarget, documentId));
        String hash = JsonUtils.sha256(payloadJson);
        int size = byteLength(payloadJson);

        // A repeat store lands on the same handle, so this is an upsert rather than a duplicate insert.
        Optional<DocumentPayload> existing = payloadRepository.findByStorageRef(location.getStorageRef());
        DocumentPayload payload;
        if (existing.isPresent()) {
            payload = existing.get();
            payload.setPayloadJson(payloadJson);
            payload.setContentHash(hash);
            payload.setSizeBytes(size);
            log.debug("Rewriting existing payload at {} for document {}", location, documentId);
        } else {
            payload = DocumentPayload.builder()
                    .storageRef(location.getStorageRef())
                    .documentId(documentId)
                    .payloadJson(payloadJson)
                    .contentHash(hash)
                    .sizeBytes(size)
                    .build();
        }
        payloadRepository.save(payload);

        log.info("Stored payload for document {} at {} ({} bytes)", documentId, location, size);
        return new StoredPayload(location, hash, size);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public StoredPayload replace(StorageLocation location, String payloadJson) {
        DocumentPayload payload = payloadRepository.findByStorageRef(location.getStorageRef())
                .orElseThrow(() -> DocumentStorageException.payloadMissing(location.getStorageRef()));

        String hash = JsonUtils.sha256(payloadJson);
        int size = byteLength(payloadJson);
        payload.setPayloadJson(payloadJson);
        payload.setContentHash(hash);
        payload.setSizeBytes(size);
        payloadRepository.save(payload);

        log.info("Replaced payload at {} for document {} ({} bytes)",
                location, payload.getDocumentId(), size);
        return new StoredPayload(location, hash, size);
    }

    @Override
    @Transactional(readOnly = true)
    public String load(StorageLocation location) {
        DocumentPayload payload = payloadRepository.findByStorageRef(location.getStorageRef())
                .orElseThrow(() -> {
                    // The header promised content that storage does not hold. That is an integrity fault, not a
                    // "not found" the caller can act on, so it is logged at error level and reported as a
                    // storage failure rather than a 404.
                    log.error("Integrity fault: no stored payload at {} referenced by a document header",
                            location);
                    return DocumentStorageException.payloadMissing(location.getStorageRef());
                });
        return payload.getPayloadJson();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void delete(StorageLocation location) {
        Optional<DocumentPayload> existing = payloadRepository.findByStorageRef(location.getStorageRef());
        if (!existing.isPresent()) {
            // Absent is the desired end state, so this is not a failure. Deletion has to stay idempotent for
            // retention tooling and for rolling back a failed creation.
            log.debug("Nothing to delete at {}", location);
            return;
        }
        payloadRepository.delete(existing.get());
        log.info("Deleted payload at {} for document {}", location, existing.get().getDocumentId());
    }

    @Override
    public boolean supports(String storageTarget) {
        // Every configured target is served by the database today. A future adapter claims specific targets and a
        // dispatcher consults this method; until then, answering honestly means answering yes.
        return storageTarget != null && !storageTarget.trim().isEmpty();
    }

    /**
     * Derives the storage handle for a document.
     *
     * @param storageTarget logical destination
     * @param documentId    owning document
     * @return a handle within the column width
     * @throws DocumentStorageException when the composed handle would not fit, which means the configured target
     *         name is unusable and should fail loudly rather than be silently shortened into a collision
     */
    private String buildRef(String storageTarget, String documentId) {
        String ref = storageTarget + "/" + documentId;
        if (ref.length() > MAX_REF_LENGTH) {
            throw new DocumentStorageException("Storage target " + storageTarget
                    + " produces a handle longer than " + MAX_REF_LENGTH + " characters");
        }
        return ref;
    }

    private int byteLength(String payloadJson) {
        return payloadJson == null ? 0 : payloadJson.getBytes(StandardCharsets.UTF_8).length;
    }
}
