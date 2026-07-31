package com.company.documents.repository;

import com.company.documents.entity.DocumentAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Append-only persistence gateway for document history.
 *
 * <h2>Why this does not extend {@code JpaRepository}</h2>
 * <p>Deliberately built on the bare {@link Repository} marker and declaring only the methods it needs.
 * Extending {@code JpaRepository} would publish {@code delete}, {@code deleteAll},
 * {@code deleteAllInBatch} and {@code saveAndFlush} on the audit trail, leaving "history is never
 * rewritten" as a code-review convention that one hurried change could break. Here the capability simply
 * does not exist: there is no compiling way to remove or amend an audit entry through this interface.</p>
 *
 * <p>{@link DocumentAudit} reinforces it from the other side &mdash; the entity has no setters, so a
 * loaded entry cannot be mutated into a dirty state that Hibernate would flush.</p>
 *
 * <p>No stereotype annotation is needed: Spring Data discovers any interface extending
 * {@link Repository}. The {@code @Repository} annotation is omitted rather than fully qualified only
 * because {@code org.springframework.stereotype.Repository} would clash with the imported marker of the
 * same simple name.</p>
 */
public interface DocumentAuditRepository extends Repository<DocumentAudit, Long> {

    /**
     * Appends an entry to a document's history.
     *
     * <p>The only write operation this interface offers. Called inside the same transaction as the change
     * being recorded, so a failure to write history rolls back the change itself.</p>
     *
     * @param entry entry to append, must be unsaved
     * @return the persisted entry, with its generated identifier
     */
    DocumentAudit save(DocumentAudit entry);

    /**
     * Returns one page of a document's history, newest first.
     *
     * <p>Ordered by revision rather than by timestamp: two entries written in the same millisecond would
     * order arbitrarily by date, whereas revisions are strictly sequential. Backed by the composite index
     * on {@code (document_id, revision)}, so the ordering costs no sort.</p>
     *
     * @param documentId document whose history is wanted
     * @param pageable   page request
     * @return the requested page, newest entry first
     */
    Page<DocumentAudit> findByDocumentIdOrderByRevisionDesc(String documentId, Pageable pageable);

    /**
     * Returns a document's complete history, oldest first.
     *
     * <p>For export and reconciliation, where the caller genuinely needs every entry. Ordinary history
     * browsing should use the paged variant.</p>
     *
     * @param documentId document whose history is wanted
     * @return every entry, oldest first; empty when the document has no history
     */
    List<DocumentAudit> findByDocumentIdOrderByRevisionAsc(String documentId);

    /**
     * Loads the entry for one specific revision of a document.
     *
     * <p>Deliberately {@code findFirst ... OrderByAuditIdDesc} rather than a plain unique lookup. Nothing
     * in the schema guarantees one entry per revision &mdash; a single transaction that touched a document
     * twice would flush one version increment and could produce two entries &mdash; and a reporting call
     * must not fail with an incorrect-result-size error because of it. The most recently appended entry
     * for the revision is the authoritative one.</p>
     *
     * @param documentId document whose snapshot is wanted
     * @param revision   revision to load
     * @return the entry, or empty when that revision was never recorded
     */
    Optional<DocumentAudit> findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(String documentId,
                                                                              Long revision);

    /**
     * Loads the most recent entry of a document's history.
     *
     * @param documentId document whose latest entry is wanted
     * @return the newest entry, or empty when the document has no history
     */
    Optional<DocumentAudit> findFirstByDocumentIdOrderByRevisionDesc(String documentId);

    /**
     * @param documentId document to count history for
     * @return number of recorded entries
     */
    long countByDocumentId(String documentId);
}
