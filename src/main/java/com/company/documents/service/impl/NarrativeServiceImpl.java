package com.company.documents.service.impl;

import com.company.documents.audit.AuditEvent;
import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.narrative.CreateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.NarrativeDocumentResponse;
import com.company.documents.dto.narrative.NarrativeDocumentSearchCriteria;
import com.company.documents.dto.narrative.NarrativeDocumentSummary;
import com.company.documents.dto.narrative.RestoreDocumentRequest;
import com.company.documents.dto.narrative.SaveDraftRequest;
import com.company.documents.dto.narrative.UpdateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.VerifyDocumentRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.AuditAction;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.mapper.NarrativeDocumentMapper;
import com.company.documents.repository.NarrativeDocumentRepository;
import com.company.documents.repository.specification.NarrativeDocumentSpecifications;
import com.company.documents.service.AuditService;
import com.company.documents.service.DocumentStorageService;
import com.company.documents.service.MetadataService;
import com.company.documents.service.NarrativeService;
import com.company.documents.service.PreFillService;
import com.company.documents.service.StorageLocation;
import com.company.documents.service.StoredPayload;
import com.company.documents.service.ValidationService;
import com.company.documents.util.JsonUtils;
import com.company.documents.validation.ValidationMode;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.Function;

/**
 * Authoring and lifecycle of narrative documents.
 *
 * <h2>Every mutation is one transaction over three writes</h2>
 * <p>Header, payload and audit entry commit together or not at all. Two mechanisms make that structural rather than
 * hoped for: the storage adapter and {@code AuditService#record} both declare
 * {@link org.springframework.transaction.annotation.Propagation#MANDATORY}, so neither can be executed outside a
 * transaction this class opened.</p>
 *
 * <h2>Why every write flushes before auditing</h2>
 * <p>{@code saveAndFlush} is used rather than {@code save} throughout. The audit entry records the document's
 * revision, and JPA only assigns or increments {@code @Version} at flush time. Auditing before the flush would record
 * the <em>previous</em> revision &mdash; or {@code null} on a create &mdash; producing a history whose revision numbers
 * silently disagree with the document they describe.</p>
 *
 * <h2>Content never reaches the log</h2>
 * <p>Log lines carry identifiers, actions, statuses, revisions, actors and payload sizes. Never payloads: the audit
 * table is where content is retained, under database access control, and copying it into a log file would place
 * clinical text somewhere with entirely different retention and access rules.</p>
 */
@Slf4j
@Service
public class NarrativeServiceImpl implements NarrativeService {

    /**
     * Search order: most recently modified first, with the identifier as tie-breaker.
     *
     * <p>The tie-breaker is not cosmetic. Documents saved in the same batch can share a modified timestamp, and
     * without a second sort key their relative order is undefined &mdash; which makes paging non-deterministic and
     * lets a row appear on two consecutive pages or on neither.</p>
     */
    private static final Sort SEARCH_ORDER =
            Sort.by(Sort.Order.desc("modifiedDate"), Sort.Order.asc("id"));

    private final NarrativeDocumentRepository documentRepository;
    private final MetadataService metadataService;
    private final DocumentStorageService storageService;
    private final ValidationService validationService;
    private final AuditService auditService;
    private final PreFillService preFillService;
    private final NarrativeDocumentMapper mapper;

    public NarrativeServiceImpl(NarrativeDocumentRepository documentRepository,
                                MetadataService metadataService,
                                DocumentStorageService storageService,
                                ValidationService validationService,
                                AuditService auditService,
                                PreFillService preFillService,
                                NarrativeDocumentMapper mapper) {
        this.documentRepository = documentRepository;
        this.metadataService = metadataService;
        this.storageService = storageService;
        this.validationService = validationService;
        this.auditService = auditService;
        this.preFillService = preFillService;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public NarrativeDocumentResponse create(CreateNarrativeDocumentRequest request, String actor) {
        DocumentMetadata metadata = metadataService.requireAuthorableType(request.getDocumentType());

        // Pre-fill runs before anything is persisted, so a provider failure leaves no half-created document behind.
        JsonNode payload = request.isUsePreFill()
                ? preFillService.fetchInitialPayload(metadata, request.getPreFillParameters())
                : request.getPayload();

        String payloadJson = JsonUtils.toJson(payload);
        validationService.validatePayloadSize(payloadJson);
        validationService.validatePayload(metadata, payload, ValidationMode.COMMIT);

        // The identifier is minted before the row exists so the payload can be stored under it and the header can
        // reference the resulting handle in a single insert.
        String documentId = UUID.randomUUID().toString();
        StoredPayload stored = storageService.store(documentId, metadata.getStorageTarget(), payloadJson);

        NarrativeDocument document = NarrativeDocument.builder()
                .id(documentId)
                .documentType(metadata.getDocumentType())
                .patientId(request.getPatientId().trim())
                .status(DocumentStatus.DRAFT)
                // Copied from the type rather than referenced, so re-pointing the type later cannot orphan this
                // document's content.
                .storageTarget(metadata.getStorageTarget())
                .storageRef(stored.getLocation().getStorageRef())
                .contentHash(stored.getContentHash())
                .build();
        document.setCreatedBy(actor);
        document.setModifiedBy(actor);

        NarrativeDocument saved = documentRepository.saveAndFlush(document);

        auditService.record(AuditEvent.builder()
                .document(saved)
                .action(AuditAction.CREATE)
                .oldJson(null)
                .newJson(payloadJson)
                .actor(actor)
                .comments(request.getComments())
                .build());

        log.info("Created document id={} type={} patientId={} preFilled={} bytes={} actor={}",
                saved.getId(), saved.getDocumentType(), saved.getPatientId(),
                request.isUsePreFill(), stored.getSizeBytes(), actor);

        return mapper.toResponse(saved, payload);
    }

    @Override
    @Transactional(readOnly = true)
    public NarrativeDocumentResponse get(String id) {
        NarrativeDocument document = requireLiveDocument(id);
        JsonNode payload = JsonUtils.readTree(storageService.load(locationOf(document)));
        return mapper.toResponse(document, payload);
    }

    @Override
    @Transactional
    public NarrativeDocumentResponse update(String id, UpdateNarrativeDocumentRequest request, String actor) {
        return applyContentChange(id, request.getPayload(), request.getExpectedVersion(),
                request.getComments(), ValidationMode.COMMIT, actor);
    }

    @Override
    @Transactional
    public NarrativeDocumentResponse saveDraft(String id, SaveDraftRequest request, String actor) {
        return applyContentChange(id, request.getPayload(), request.getExpectedVersion(),
                request.getComments(), ValidationMode.DRAFT, actor);
    }

    @Override
    @Transactional
    public NarrativeDocumentResponse verify(String id, VerifyDocumentRequest request, String actor) {
        NarrativeDocument document = requireLiveDocument(id);

        validationService.validateTransition(id, document.getStatus(), DocumentStatus.VERIFIED);
        validationService.validateVersion("document " + id, request.getExpectedVersion(), document.getVersion());

        // Sign-off validates what is stored, not what was submitted: the request deliberately carries no content, so
        // the full rule set including verify-only rules runs against the persisted payload.
        DocumentMetadata metadata = metadataService.requireType(document.getDocumentType());
        String payloadJson = storageService.load(locationOf(document));
        JsonNode payload = JsonUtils.readTree(payloadJson);
        validationService.validatePayload(metadata, payload, ValidationMode.VERIFY);

        document.setStatus(DocumentStatus.VERIFIED);
        document.setVerifiedBy(actor);
        document.setVerifiedDate(LocalDateTime.now());
        document.setModifiedBy(actor);
        NarrativeDocument saved = documentRepository.saveAndFlush(document);

        // Both snapshots hold the same content, which is the honest record: verification changed the document's state,
        // not its content. Recording the after-snapshot also keeps every revision independently retrievable.
        auditService.record(AuditEvent.builder()
                .document(saved)
                .action(AuditAction.VERIFY)
                .oldJson(payloadJson)
                .newJson(payloadJson)
                .actor(actor)
                .comments(request.getComments())
                .build());

        log.info("Verified document id={} type={} revision={} verifier={}",
                saved.getId(), saved.getDocumentType(), saved.getRevision(), actor);

        return mapper.toResponse(saved, payload);
    }

    @Override
    @Transactional
    public void delete(String id, String comments, String actor) {
        NarrativeDocument document = requireLiveDocument(id);
        validationService.validateTransition(id, document.getStatus(), DocumentStatus.DELETED);

        // Read before the status changes: the audit entry must preserve what was withdrawn.
        String payloadJson = storageService.load(locationOf(document));

        DocumentStatus previous = document.getStatus();
        document.setStatus(DocumentStatus.DELETED);
        document.setModifiedBy(actor);
        NarrativeDocument saved = documentRepository.saveAndFlush(document);

        // The payload is deliberately left in storage. Restoring is then a status change rather than a recovery, and
        // the audit trail keeps a copy regardless.
        auditService.record(AuditEvent.builder()
                .document(saved)
                .action(AuditAction.DELETE)
                .oldJson(payloadJson)
                .newJson(null)
                .actor(actor)
                .comments(comments)
                .build());

        log.info("Deleted document id={} type={} previousStatus={} revision={} actor={}",
                saved.getId(), saved.getDocumentType(), previous, saved.getRevision(), actor);
    }

    @Override
    @Transactional
    public NarrativeDocumentResponse restore(String id, RestoreDocumentRequest request, String actor) {
        // findById rather than the live-only lookup: this is the one path that must see deleted rows.
        NarrativeDocument document = documentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.document(id));

        validationService.validateTransition(id, document.getStatus(), DocumentStatus.DRAFT);

        String payloadJson = storageService.load(locationOf(document));

        document.setStatus(DocumentStatus.DRAFT);
        // Sign-off does not survive a deletion. Clearing these is what forces a human to re-verify rather than
        // inheriting an attestation made before the document was withdrawn.
        document.setVerifiedBy(null);
        document.setVerifiedDate(null);
        document.setModifiedBy(actor);
        NarrativeDocument saved = documentRepository.saveAndFlush(document);

        auditService.record(AuditEvent.builder()
                .document(saved)
                .action(AuditAction.RESTORE)
                .oldJson(null)
                .newJson(payloadJson)
                .actor(actor)
                .comments(request == null ? null : request.getComments())
                .build());

        log.info("Restored document id={} type={} revision={} actor={}",
                saved.getId(), saved.getDocumentType(), saved.getRevision(), actor);

        return mapper.toResponse(saved, JsonUtils.readTree(payloadJson));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NarrativeDocumentSummary> search(NarrativeDocumentSearchCriteria criteria) {
        Page<NarrativeDocument> page = documentRepository.findAll(
                NarrativeDocumentSpecifications.matching(criteria),
                criteria.toPageable(SEARCH_ORDER));

        log.debug("Document search returned {} of {} result(s)",
                page.getNumberOfElements(), page.getTotalElements());

        return PageResponse.from(page, new Function<NarrativeDocument, NarrativeDocumentSummary>() {
            @Override
            public NarrativeDocumentSummary apply(NarrativeDocument entity) {
                return mapper.toSummary(entity);
            }
        });
    }

    /**
     * Shared implementation of the two content-changing operations.
     *
     * <p>Update and draft save differ only in validation strictness and in whether the expected revision is
     * mandatory, both of which arrive as parameters. Writing them as one method means the transaction boundary, the
     * no-op detection and the audit call cannot drift apart between the two paths.</p>
     *
     * @param id              document identifier
     * @param payload         replacement content
     * @param expectedVersion revision the client held; {@code null} skips the check, which only the draft path allows
     * @param comments        optional reason for the audit entry
     * @param mode            validation strictness
     * @param actor           acting user
     * @return the document after the change
     */
    private NarrativeDocumentResponse applyContentChange(String id, JsonNode payload, Long expectedVersion,
                                                         String comments, ValidationMode mode, String actor) {
        NarrativeDocument document = requireLiveDocument(id);

        validationService.validateEditable(id, document.getStatus());
        validationService.validateVersion("document " + id, expectedVersion, document.getVersion());

        // requireType, not requireAuthorableType: a type retired mid-edit must not strand a draft in progress.
        DocumentMetadata metadata = metadataService.requireType(document.getDocumentType());

        String newJson = JsonUtils.toJson(payload);
        validationService.validatePayloadSize(newJson);
        validationService.validatePayload(metadata, payload, mode);

        // Compare fingerprints before touching storage. An editor that autosaves on a timer submits unchanged content
        // constantly, and recording each of those as a revision would bury the real edits in noise.
        String newHash = JsonUtils.sha256(newJson);
        if (newHash.equals(document.getContentHash())) {
            log.debug("No-op {} for document id={}: content unchanged at revision {}",
                    mode, id, document.getRevision());
            return mapper.toResponse(document, payload);
        }

        StorageLocation location = locationOf(document);
        String oldJson = storageService.load(location);
        StoredPayload stored = storageService.replace(location, newJson);

        document.setContentHash(stored.getContentHash());
        document.setModifiedBy(actor);
        NarrativeDocument saved = documentRepository.saveAndFlush(document);

        auditService.record(AuditEvent.builder()
                .document(saved)
                .action(AuditAction.UPDATE)
                .oldJson(oldJson)
                .newJson(newJson)
                .actor(actor)
                .comments(comments)
                .build());

        log.info("Updated document id={} type={} mode={} revision={} bytes={} actor={}",
                saved.getId(), saved.getDocumentType(), mode, saved.getRevision(),
                stored.getSizeBytes(), actor);

        return mapper.toResponse(saved, payload);
    }

    /**
     * Loads a document that is not soft deleted.
     *
     * @param id document identifier
     * @return the live document
     * @throws ResourceNotFoundException when unknown or deleted. A deleted document is reported as absent rather than
     *         as forbidden: whether a given identifier was ever a document is not something an unauthorised caller
     *         should be able to probe.
     */
    private NarrativeDocument requireLiveDocument(String id) {
        return documentRepository.findByIdAndStatusNot(id, DocumentStatus.DELETED)
                .orElseThrow(() -> ResourceNotFoundException.document(id));
    }

    private StorageLocation locationOf(NarrativeDocument document) {
        return new StorageLocation(document.getStorageTarget(), document.getStorageRef());
    }
}
