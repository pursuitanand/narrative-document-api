package com.company.documents.repository;

import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Persistence gateway for narrative document headers.
 *
 * <p>Reads here never touch narrative content: the payload lives behind
 * {@code DocumentStorageService}, so even a hundred-row search page stays a narrow row read.</p>
 *
 * <p>Note the absence of a {@code deleteById} usage anywhere in the service layer. Deletion of a
 * document is a status transition, not a row removal &mdash; the inherited {@code delete} methods exist
 * only because {@link JpaRepository} declares them, and are reserved for data-retention tooling.</p>
 */
@Repository
public interface NarrativeDocumentRepository
        extends JpaRepository<NarrativeDocument, String>, JpaSpecificationExecutor<NarrativeDocument> {

    /**
     * Loads a document header excluding soft-deleted rows.
     *
     * <p>Used by the read and edit paths, so a deleted document is reported as absent rather than served
     * as if it were live. The restore path uses {@link #findById(Object)} instead, because it
     * specifically needs to see deleted rows.</p>
     *
     * @param id      document identifier
     * @param status  status to exclude, normally {@link DocumentStatus#DELETED}
     * @return the header, or empty when unknown or in the excluded status
     */
    Optional<NarrativeDocument> findByIdAndStatusNot(String id, DocumentStatus status);

    /**
     * Counts live documents of a document type.
     *
     * <p>Guards the retirement of a configuration: a type with live documents can still be retired
     * (authoring stops, existing documents keep working), but the caller is told how many documents are
     * affected so the decision is informed rather than blind.</p>
     *
     * @param documentType business key
     * @param status       status to exclude, normally {@link DocumentStatus#DELETED}
     * @return number of documents of this type not in the excluded status
     */
    long countByDocumentTypeAndStatusNot(String documentType, DocumentStatus status);

    /**
     * Counts documents of a document type in a given status.
     *
     * @param documentType business key
     * @param status       status to match
     * @return number of matching documents
     */
    long countByDocumentTypeAndStatus(String documentType, DocumentStatus status);
}
