package com.company.documents.service;

import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.narrative.CreateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.NarrativeDocumentResponse;
import com.company.documents.dto.narrative.NarrativeDocumentSearchCriteria;
import com.company.documents.dto.narrative.NarrativeDocumentSummary;
import com.company.documents.dto.narrative.RestoreDocumentRequest;
import com.company.documents.dto.narrative.SaveDraftRequest;
import com.company.documents.dto.narrative.UpdateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.VerifyDocumentRequest;
import com.company.documents.exception.InvalidStatusTransitionException;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.exception.StaleVersionException;

/**
 * Authoring and lifecycle of narrative documents.
 *
 * <h2>Transaction boundary</h2>
 * <p>Each method here is one transaction covering three writes: the document header, the payload through
 * {@link DocumentStorageService}, and the audit entry through {@link AuditService}. All three commit together
 * or none do. That is the property the audit requirement rests on &mdash; a document whose content changed but
 * whose history did not record it would be worse than no history at all.</p>
 *
 * <h2>Where content goes</h2>
 * <p>This service never touches a storage table. It resolves the document's type through
 * {@link MetadataService}, reads the storage target from it, and hands both the target and the content to the
 * storage adapter. That indirection is why moving narratives to an object store later touches one class.</p>
 */
public interface NarrativeService {

    /**
     * Creates a document, either from supplied content or from its type's pre-fill provider.
     *
     * <p>The new document starts in {@link com.company.documents.entity.enums.DocumentStatus#DRAFT} and records
     * a {@code CREATE} audit entry whose snapshot is the initial content.</p>
     *
     * @param request validated creation request
     * @param actor   acting user, recorded as the author
     * @return the created document, including its assigned identifier and initial content
     * @throws ResourceNotFoundException when the document type is unknown
     * @throws com.company.documents.exception.ValidationFailedException when the type is not authorable or the
     *         payload fails a configured rule
     * @throws com.company.documents.exception.PreFillException when pre-fill was requested and the provider
     *         failed or is not configured
     */
    NarrativeDocumentResponse create(CreateNarrativeDocumentRequest request, String actor);

    /**
     * Reads a document with its content.
     *
     * @param id document identifier
     * @return the document and its payload
     * @throws ResourceNotFoundException when the id is unknown or the document is deleted
     * @throws com.company.documents.exception.DocumentStorageException when the header references content that
     *         storage does not hold
     */
    NarrativeDocumentResponse get(String id);

    /**
     * Replaces a document's content as a committed change.
     *
     * <p>Applies every configured rule except those marked verify-only, requires the client's revision to be
     * current, and records an {@code UPDATE} audit entry holding both the previous and the new content.</p>
     *
     * <p>A submission whose content is byte-identical to what is stored is accepted and recorded as a no-op: no
     * revision increment and no audit entry, because a history full of "changed nothing" entries makes the real
     * changes harder to find.</p>
     *
     * @param id      document identifier
     * @param request validated replacement content and expected revision
     * @param actor   acting user, recorded as the modifier
     * @return the updated document
     * @throws ResourceNotFoundException when the id is unknown or the document is deleted
     * @throws InvalidStatusTransitionException when the document is verified and therefore locked
     * @throws StaleVersionException when the client's revision is not current
     * @throws com.company.documents.exception.ValidationFailedException when a configured rule fails
     */
    NarrativeDocumentResponse update(String id, UpdateNarrativeDocumentRequest request, String actor);

    /**
     * Saves work in progress.
     *
     * <p>Differs from {@link #update} in strictness, not in effect: verify-only rules are skipped and the
     * expected revision is optional. The document stays in {@code DRAFT} and an {@code UPDATE} audit entry is
     * still written &mdash; a draft save is a real content change and history must show it.</p>
     *
     * @param id      document identifier
     * @param request validated draft content
     * @param actor   acting user, recorded as the modifier
     * @return the saved document
     * @throws ResourceNotFoundException when the id is unknown or the document is deleted
     * @throws InvalidStatusTransitionException when the document is verified and therefore locked
     * @throws StaleVersionException when an expected revision was supplied and is not current
     * @throws com.company.documents.exception.ValidationFailedException when a structural rule fails
     */
    NarrativeDocumentResponse saveDraft(String id, SaveDraftRequest request, String actor);

    /**
     * Signs a document off and locks it.
     *
     * <p>Applies the full rule set including verify-only rules, stamps {@code verifiedBy} and
     * {@code verifiedDate}, moves the document to
     * {@link com.company.documents.entity.enums.DocumentStatus#VERIFIED} and records a {@code VERIFY} audit
     * entry. After this the content cannot be modified; the only remaining transition is deletion.</p>
     *
     * <p>Content is not accepted here. The verifier signs off the revision they read, which is why
     * {@code expectedVersion} is mandatory on this operation.</p>
     *
     * @param id      document identifier
     * @param request expected revision and optional sign-off note
     * @param actor   acting user, recorded as the verifier
     * @return the verified, locked document
     * @throws ResourceNotFoundException when the id is unknown or the document is deleted
     * @throws InvalidStatusTransitionException when the document is already verified or is deleted
     * @throws StaleVersionException when the client's revision is not current
     * @throws com.company.documents.exception.ValidationFailedException when a configured rule fails, including
     *         verify-only rules
     */
    NarrativeDocumentResponse verify(String id, VerifyDocumentRequest request, String actor);

    /**
     * Soft deletes a document.
     *
     * <p>Moves it to {@link com.company.documents.entity.enums.DocumentStatus#DELETED} and records a
     * {@code DELETE} audit entry whose "before" snapshot preserves the content. The payload is left in storage,
     * so a restore is a status change rather than a recovery operation. Verified documents may be deleted;
     * sign-off locks content, it does not prevent withdrawal.</p>
     *
     * @param id       document identifier
     * @param comments optional reason recorded on the audit entry
     * @param actor    acting user, recorded as the modifier
     * @throws ResourceNotFoundException when the id is unknown or the document is already deleted
     */
    void delete(String id, String comments, String actor);

    /**
     * Restores a soft-deleted document.
     *
     * <p>Always returns it to {@code DRAFT}, even if it was verified when deleted, so that a human re-confirms
     * sign-off rather than inheriting an attestation across a deletion. Records a {@code RESTORE} audit
     * entry.</p>
     *
     * @param id      document identifier
     * @param request optional reason
     * @param actor   acting user, recorded as the modifier
     * @return the restored document, in {@code DRAFT}
     * @throws ResourceNotFoundException when the id is unknown
     * @throws InvalidStatusTransitionException when the document is not deleted
     */
    NarrativeDocumentResponse restore(String id, RestoreDocumentRequest request, String actor);

    /**
     * Searches documents.
     *
     * <p>Returns payload-free summaries: a search reads narrow header rows and never touches the storage
     * adapter. Clients fetch content for the one document they open.</p>
     *
     * @param criteria validated search criteria, which must carry at least one discriminating filter
     * @return matching summaries, most recently modified first
     */
    PageResponse<NarrativeDocumentSummary> search(NarrativeDocumentSearchCriteria criteria);
}
