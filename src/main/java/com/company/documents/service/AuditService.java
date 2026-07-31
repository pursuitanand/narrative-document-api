package com.company.documents.service;

import com.company.documents.audit.AuditEvent;
import com.company.documents.dto.audit.AuditHistoryCriteria;
import com.company.documents.dto.audit.DocumentAuditResponse;
import com.company.documents.dto.audit.DocumentVersionDiffResponse;
import com.company.documents.dto.audit.DocumentVersionResponse;
import com.company.documents.dto.common.PageResponse;
import com.company.documents.exception.ResourceNotFoundException;

/**
 * Records and serves document history.
 *
 * <h2>One write method, no update or delete</h2>
 * <p>The interface offers exactly one way to change history: append. There is no method to amend or remove an
 * entry, and {@link com.company.documents.repository.DocumentAuditRepository} does not expose one either, so the
 * requirement "never overwrite history" is a property of the type system rather than a rule someone has to
 * remember.</p>
 *
 * <h2>Transaction participation</h2>
 * <p>{@link #record} must be called inside the caller's transaction, never in a new or asynchronous one. If the
 * audit write fails, the change it describes must fail with it. An audit trail that is written on a best-effort
 * basis is a record of what probably happened, which is worth very little when someone is asking what actually
 * happened to a clinical document.</p>
 */
public interface AuditService {

    /**
     * Appends an entry to a document's history.
     *
     * <p>The revision, type and status recorded come from the document carried by the event, so they cannot
     * disagree with the row that was just written. Call this after applying the change to the document, within the
     * same transaction.</p>
     *
     * @param event what happened, including before and after snapshots
     */
    void record(AuditEvent event);

    /**
     * Returns one page of a document's history, newest first.
     *
     * <p>Entries carry no content snapshots &mdash; see
     * {@link DocumentAuditResponse} for why &mdash; but do report whether a snapshot exists for each revision, so
     * a client knows which entries are worth opening.</p>
     *
     * @param documentId document whose history is wanted
     * @param criteria   validated paging parameters
     * @return the requested page of history
     * @throws ResourceNotFoundException when the document does not exist. A document that exists but has no
     *         history yields an empty page, which is a different answer and deliberately distinguished.
     */
    PageResponse<DocumentAuditResponse> getHistory(String documentId, AuditHistoryCriteria criteria);

    /**
     * Returns the content of one historical revision.
     *
     * <p>Served from a single stored snapshot: because every entry holds a complete copy rather than a diff, no
     * change chain has to be replayed and one damaged entry cannot make later revisions unreadable.</p>
     *
     * @param documentId document whose snapshot is wanted
     * @param revision   revision to load
     * @return the content as it stood at that revision
     * @throws ResourceNotFoundException when the document or that revision was never recorded
     */
    DocumentVersionResponse getVersion(String documentId, long revision);

    /**
     * Compares two revisions of a document field by field.
     *
     * <p>The diff is computed on read from the two stored snapshots and never persisted: a stored diff would be a
     * second source of truth able to disagree with the snapshots it describes.</p>
     *
     * <p>The arguments are ordered older-then-newer for the caller's convenience only; implementations normalise the
     * pair, so a reversed request produces the same comparison rather than an inverted one.</p>
     *
     * @param documentId   document to compare
     * @param fromRevision older revision
     * @param toRevision   newer revision
     * @return the differences, ordered by field path
     * @throws ResourceNotFoundException when the document or either revision was never recorded
     */
    DocumentVersionDiffResponse compare(String documentId, long fromRevision, long toRevision);
}
