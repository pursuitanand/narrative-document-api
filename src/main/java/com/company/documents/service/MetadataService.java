package com.company.documents.service;

import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.metadata.CreateDocumentMetadataRequest;
import com.company.documents.dto.metadata.DocumentMetadataResponse;
import com.company.documents.dto.metadata.DocumentMetadataSearchCriteria;
import com.company.documents.dto.metadata.UpdateDocumentMetadataRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.exception.ResourceNotFoundException;

/**
 * Manages document-type configuration &mdash; the replacement for editing XML config files.
 *
 * <h2>Actor is a parameter, not ambient state</h2>
 * <p>Every mutating method takes the acting user explicitly. Resolving it inside the service from a
 * thread-local request context would make these methods untestable without a servlet environment and would
 * hide a dependency that the audit trail depends on. Controllers resolve the actor via
 * {@link CurrentUserProvider} and pass it down.</p>
 */
public interface MetadataService {

    /**
     * Returns configurations matching a filter.
     *
     * <p>Retired configurations are excluded unless the criteria ask for them, so a caller populating a
     * document picker cannot accidentally offer a withdrawn type.</p>
     *
     * @param criteria validated filter and paging
     * @return matching configurations, ordered by category then display name &mdash; the order a document picker
     *         presents them in, and stable across pages, which creation order would not be
     */
    PageResponse<DocumentMetadataResponse> search(DocumentMetadataSearchCriteria criteria);

    /**
     * Returns one configuration by business key.
     *
     * <p>Includes retired configurations: rendering a historical document must still be able to resolve the
     * type it was authored under.</p>
     *
     * @param documentType business key, matched case-insensitively
     * @return the configuration
     * @throws ResourceNotFoundException when no such type was ever registered
     */
    DocumentMetadataResponse getByDocumentType(String documentType);

    /**
     * Loads the configuration a new document may be authored against.
     *
     * <p>Returns the entity rather than a DTO, and is the one method here that does. It is a
     * service-to-service call &mdash; {@code NarrativeService} needs the storage target, the pre-fill block
     * and the rule list as domain objects, and re-mapping a DTO back into them would be a pointless round
     * trip. No controller calls this method; the entity never leaves the service layer.</p>
     *
     * @param documentType business key, matched case-insensitively
     * @return the active configuration
     * @throws ResourceNotFoundException when the type is unknown
     * @throws com.company.documents.exception.ValidationFailedException when the type is retired or
     *         display-only, and therefore cannot be authored against
     */
    DocumentMetadata requireAuthorableType(String documentType);

    /**
     * Loads a configuration for use with an <em>existing</em> document, without requiring it to be authorable.
     *
     * <p>The distinction from {@link #requireAuthorableType} matters in practice. Retiring a document type must stop
     * new documents being created against it, but it must not freeze the drafts already in flight: a clinician
     * halfway through a narrative should not lose the ability to finish and verify it because an administrator
     * withdrew the template that morning. Editing an existing document therefore resolves its type through this
     * method, which enforces existence only.</p>
     *
     * <p>Like {@link #requireAuthorableType}, this returns the entity for service-to-service use and is never
     * reachable from a controller.</p>
     *
     * @param documentType business key, matched case-insensitively
     * @return the configuration, active or retired
     * @throws ResourceNotFoundException when no such type was ever registered
     */
    DocumentMetadata requireType(String documentType);

    /**
     * Registers a new document type.
     *
     * @param request validated configuration
     * @param actor   acting user, recorded as the creator
     * @return the persisted configuration
     * @throws com.company.documents.exception.DuplicateResourceException when the key is already taken
     * @throws com.company.documents.exception.ValidationFailedException when the configuration is incoherent
     */
    DocumentMetadataResponse create(CreateDocumentMetadataRequest request, String actor);

    /**
     * Replaces a configuration in full.
     *
     * @param id      surrogate key of the configuration
     * @param request validated replacement, carrying the revision the client read
     * @param actor   acting user, recorded as the modifier
     * @return the updated configuration
     * @throws ResourceNotFoundException when the id is unknown
     * @throws com.company.documents.exception.StaleVersionException when the client's revision is not current
     * @throws com.company.documents.exception.ValidationFailedException when the configuration is incoherent
     */
    DocumentMetadataResponse update(Long id, UpdateDocumentMetadataRequest request, String actor);

    /**
     * Retires a configuration.
     *
     * <p>Soft delete only, and never a row removal: documents reference their type by name, so a hard delete
     * would strand every document ever authored against it. Retiring stops new authoring and hides the type
     * from pickers while leaving existing documents fully readable.</p>
     *
     * <p>Retiring a type that still has live documents is permitted, because withdrawing a form from use while
     * its completed instances remain valid is exactly what retirement means. The count of affected documents is
     * logged so the decision is auditable.</p>
     *
     * @param id    surrogate key of the configuration
     * @param actor acting user, recorded as the modifier
     * @throws ResourceNotFoundException when the id is unknown
     */
    void retire(Long id, String actor);

    /**
     * Returns a retired configuration to service.
     *
     * <p>The counterpart to {@link #retire}, and the correct answer to a duplicate-key error on create: since a
     * retired key cannot be re-registered, restoring is the only way back.</p>
     *
     * @param id    surrogate key of the configuration
     * @param actor acting user, recorded as the modifier
     * @return the reactivated configuration
     * @throws ResourceNotFoundException when the id is unknown
     */
    DocumentMetadataResponse restore(Long id, String actor);
}
