package com.company.documents.service;

import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.exception.InvalidStatusTransitionException;
import com.company.documents.exception.ValidationFailedException;
import com.company.documents.validation.ValidationMode;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Business validation that Bean Validation cannot express.
 *
 * <h2>Division of labour</h2>
 * <p>Annotations on the DTOs cover the fixed contract: required fields, lengths, patterns, enum membership.
 * They run before any business code and are the right tool for anything knowable from the request alone.
 * This service covers everything else, which is precisely the rules that need state or configuration:</p>
 * <ul>
 *     <li>uniqueness, which needs the database;</li>
 *     <li>payload rules stored <em>per document type</em>, which need the metadata row;</li>
 *     <li>lifecycle rules, which need the document's current state;</li>
 *     <li>configuration coherence, such as a pre-fill block whose parameters contradict each other.</li>
 * </ul>
 *
 * <p>Every method throws rather than returning a boolean or a result object. A validation that can be
 * ignored by forgetting to check its return value is not validation, and the exception carries the whole
 * set of failures, so nothing is lost by not returning them.</p>
 */
public interface ValidationService {

    /**
     * Checks that a document type may be registered under the requested key.
     *
     * @param documentType normalised business key
     * @throws com.company.documents.exception.DuplicateResourceException when the key is already taken,
     *         whether by an active or a retired configuration
     */
    void validateDocumentTypeAvailable(String documentType);

    /**
     * Checks the internal coherence of a pre-fill configuration and its rule list.
     *
     * <p>Bean Validation already established that the required fields are present. This catches the
     * contradictions it cannot see: two parameters bound to the same request name, a rule whose value does
     * not parse for its rule type, a regular expression that will not compile. Rejecting these at write time
     * means an authoring request can never fail on a rule that was already broken when it was saved.</p>
     *
     * @param metadata configuration about to be persisted, populated but not yet saved
     * @throws ValidationFailedException collecting every incoherence found
     */
    void validateMetadataCoherence(DocumentMetadata metadata);

    /**
     * Checks that a document type is available for authoring new documents.
     *
     * @param metadata configuration of the requested type
     * @throws ValidationFailedException when the type is retired, or is marked display-only and therefore
     *         cannot have documents authored against it at all
     */
    void validateTypeIsAuthorable(DocumentMetadata metadata);

    /**
     * Applies the document type's configured rules to a payload.
     *
     * @param metadata configuration supplying the rules
     * @param payload  content to check; must be non-null and well-formed, guaranteed by the API layer
     * @param mode     how strictly to apply rules marked verify-only
     * @throws ValidationFailedException collecting every rule that failed, not just the first
     */
    void validatePayload(DocumentMetadata metadata, JsonNode payload, ValidationMode mode);

    /**
     * Checks that a payload is within the configured size limit.
     *
     * <p>Separate from the rule engine because it guards this service rather than the document: every payload
     * is snapshotted into the audit trail twice per update, so an unbounded payload is an unbounded audit
     * table.</p>
     *
     * @param payloadJson serialised payload
     * @throws ValidationFailedException when the payload exceeds the configured maximum
     */
    void validatePayloadSize(String payloadJson);

    /**
     * Checks that a lifecycle transition is permitted.
     *
     * <p>Delegates the rule itself to {@link DocumentStatus#canTransitionTo(DocumentStatus)} so the state
     * machine has exactly one definition; this method exists to turn a {@code false} into the right exception
     * with the right message.</p>
     *
     * @param documentId document being transitioned, for the message
     * @param from       current state
     * @param to         requested state
     * @throws InvalidStatusTransitionException when the transition is not permitted
     */
    void validateTransition(String documentId, DocumentStatus from, DocumentStatus to);

    /**
     * Checks that a document is in a state that permits its content to change.
     *
     * @param documentId document being modified, for the message
     * @param status     current state
     * @throws InvalidStatusTransitionException when the document is locked or deleted
     */
    void validateEditable(String documentId, DocumentStatus status);

    /**
     * Checks a client-supplied revision against the current one.
     *
     * @param resource        identifier of the resource, for the message
     * @param expectedVersion revision the client believes is current; {@code null} skips the check, which the
     *                        draft-save path allows deliberately
     * @param actualVersion   revision that is current
     * @throws com.company.documents.exception.StaleVersionException when the two differ
     */
    void validateVersion(String resource, Long expectedVersion, Long actualVersion);
}
