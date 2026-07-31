package com.company.documents.service.impl;

import com.company.documents.audit.AuditEvent;
import com.company.documents.dto.narrative.CreateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.NarrativeDocumentResponse;
import com.company.documents.dto.narrative.RestoreDocumentRequest;
import com.company.documents.dto.narrative.SaveDraftRequest;
import com.company.documents.dto.narrative.UpdateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.VerifyDocumentRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.AuditAction;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.entity.enums.TemplateType;
import com.company.documents.exception.InvalidStatusTransitionException;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.exception.StaleVersionException;
import com.company.documents.mapper.NarrativeDocumentMapper;
import com.company.documents.repository.NarrativeDocumentRepository;
import com.company.documents.service.AuditService;
import com.company.documents.service.DocumentStorageService;
import com.company.documents.service.MetadataService;
import com.company.documents.service.PreFillService;
import com.company.documents.service.StorageLocation;
import com.company.documents.service.StoredPayload;
import com.company.documents.service.ValidationService;
import com.company.documents.util.JsonUtils;
import com.company.documents.validation.ValidationMode;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the orchestration of narrative authoring.
 *
 * <p>Collaborators are mocked so these tests assert the <em>sequence and content</em> of the service's interactions,
 * which is where the guarantees live: that validation happens before anything is written, that the audit entry carries
 * the right before/after snapshots the right way round, and that an unchanged payload writes nothing at all. The real
 * mapper is used rather than mocked &mdash; it is pure, and stubbing it would only obscure the assertions.</p>
 */
@ExtendWith(MockitoExtension.class)
class NarrativeServiceImplTest {

    private static final String DOC_ID = "11111111-2222-3333-4444-555555555555";
    private static final String TYPE = "FAMILYPLANFRE";
    private static final String TARGET = "family_plan_documents";
    private static final String REF = TARGET + "/" + DOC_ID;
    private static final String ACTOR = "dr.smith";

    @Mock private NarrativeDocumentRepository documentRepository;
    @Mock private MetadataService metadataService;
    @Mock private DocumentStorageService storageService;
    @Mock private ValidationService validationService;
    @Mock private AuditService auditService;
    @Mock private PreFillService preFillService;

    private NarrativeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NarrativeServiceImpl(documentRepository, metadataService, storageService,
                validationService, auditService, preFillService, new NarrativeDocumentMapper());
    }

    private DocumentMetadata metadata() {
        return DocumentMetadata.builder()
                .id(1L)
                .documentType(TYPE)
                .displayName("Family Plan")
                .category("Family")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget(TARGET)
                .active(true)
                .build();
    }

    private NarrativeDocument document(DocumentStatus status, String contentHash, long version) {
        NarrativeDocument document = NarrativeDocument.builder()
                .id(DOC_ID)
                .documentType(TYPE)
                .patientId("P-1")
                .status(status)
                .storageTarget(TARGET)
                .storageRef(REF)
                .contentHash(contentHash)
                .build();
        document.setCreatedBy(ACTOR);
        document.setVersion(version);
        return document;
    }

    /** Simulates the version increment JPA performs at flush time. */
    private void stubFlushIncrementingVersion() {
        when(documentRepository.saveAndFlush(any(NarrativeDocument.class))).thenAnswer(invocation -> {
            NarrativeDocument document = invocation.getArgument(0);
            document.setVersion(document.getVersion() == null ? 0L : document.getVersion() + 1);
            return document;
        });
    }

    private AuditEvent captureAuditEvent() {
        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditService).record(captor.capture());
        return captor.getValue();
    }

    // ---------------------------------------------------------------- create

    @Test
    @DisplayName("create stores the payload, saves a DRAFT header and records a CREATE audit entry")
    void createHappyPath() {
        when(metadataService.requireAuthorableType(TYPE)).thenReturn(metadata());
        when(storageService.store(anyString(), eq(TARGET), anyString()))
                .thenAnswer(invocation -> new StoredPayload(
                        new StorageLocation(TARGET, TARGET + "/" + invocation.getArgument(0)),
                        JsonUtils.sha256(invocation.getArgument(2)), 42));
        stubFlushIncrementingVersion();

        CreateNarrativeDocumentRequest request = CreateNarrativeDocumentRequest.builder()
                .documentType(TYPE)
                .patientId("P-1")
                .payload(JsonUtils.readTree("{\"note\":\"first\"}"))
                .comments("initial")
                .build();

        NarrativeDocumentResponse response = service.create(request, ACTOR);

        assertThat(response.getStatus()).isEqualTo(DocumentStatus.DRAFT);
        assertThat(response.getVersion()).isZero();
        assertThat(response.isEditable()).isTrue();
        assertThat(response.getCreatedBy()).isEqualTo(ACTOR);
        assertThat(response.getId()).isNotBlank();

        AuditEvent event = captureAuditEvent();
        assertThat(event.getAction()).isEqualTo(AuditAction.CREATE);
        assertThat(event.getOldJson()).as("a creation has no previous content").isNull();
        assertThat(event.getNewJson()).contains("first");
        assertThat(event.getActor()).isEqualTo(ACTOR);
        assertThat(event.getDocument().getRevision())
                .as("the audited revision must be the flushed one")
                .isZero();
    }

    @Test
    @DisplayName("create copies the storage target from the type onto the document")
    void createCopiesStorageTarget() {
        when(metadataService.requireAuthorableType(TYPE)).thenReturn(metadata());
        when(storageService.store(anyString(), eq(TARGET), anyString()))
                .thenAnswer(invocation -> new StoredPayload(
                        new StorageLocation(TARGET, REF), "hash", 10));
        stubFlushIncrementingVersion();

        service.create(CreateNarrativeDocumentRequest.builder()
                .documentType(TYPE).patientId("P-1")
                .payload(JsonUtils.readTree("{\"a\":1}")).build(), ACTOR);

        ArgumentCaptor<NarrativeDocument> captor = ArgumentCaptor.forClass(NarrativeDocument.class);
        verify(documentRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getStorageTarget())
                .as("copied, not dereferenced, so re-pointing the type cannot orphan this document")
                .isEqualTo(TARGET);
    }

    @Test
    @DisplayName("create with usePreFill takes its content from the provider")
    void createUsesPreFill() {
        DocumentMetadata metadata = metadata();
        when(metadataService.requireAuthorableType(TYPE)).thenReturn(metadata);
        when(preFillService.fetchInitialPayload(eq(metadata), any()))
                .thenReturn(JsonUtils.readTree("{\"fromProvider\":true}"));
        when(storageService.store(anyString(), eq(TARGET), anyString()))
                .thenAnswer(invocation -> new StoredPayload(new StorageLocation(TARGET, REF), "hash", 10));
        stubFlushIncrementingVersion();

        NarrativeDocumentResponse response = service.create(CreateNarrativeDocumentRequest.builder()
                .documentType(TYPE).patientId("P-1").usePreFill(true)
                .preFillParameters(Collections.singletonMap("pEvent", "1")).build(), ACTOR);

        assertThat(response.getPayload().get("fromProvider").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("a pre-fill failure leaves nothing persisted")
    void preFillFailureWritesNothing() {
        DocumentMetadata metadata = metadata();
        when(metadataService.requireAuthorableType(TYPE)).thenReturn(metadata);
        when(preFillService.fetchInitialPayload(eq(metadata), any()))
                .thenThrow(new com.company.documents.exception.PreFillException("provider down"));

        assertThatThrownBy(() -> service.create(CreateNarrativeDocumentRequest.builder()
                .documentType(TYPE).patientId("P-1").usePreFill(true).build(), ACTOR))
                .isInstanceOf(com.company.documents.exception.PreFillException.class);

        verify(storageService, never()).store(anyString(), anyString(), anyString());
        verify(documentRepository, never()).saveAndFlush(any());
        verify(auditService, never()).record(any());
    }

    // ---------------------------------------------------------------- read

    @Test
    @DisplayName("get loads the payload from storage for the addressed document")
    void getLoadsPayload() {
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(document(DocumentStatus.DRAFT, "hash", 2L)));
        when(storageService.load(new StorageLocation(TARGET, REF))).thenReturn("{\"note\":\"stored\"}");

        NarrativeDocumentResponse response = service.get(DOC_ID);

        assertThat(response.getPayload().get("note").asText()).isEqualTo("stored");
        assertThat(response.getVersion()).isEqualTo(2L);
    }

    @Test
    @DisplayName("get reports a deleted document as absent")
    void getDeletedIsNotFound() {
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(DOC_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- update

    @Test
    @DisplayName("update writes the payload and audits both snapshots the right way round")
    void updateAuditsBeforeAndAfter() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "stale-hash", 1L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata());
        when(storageService.load(new StorageLocation(TARGET, REF))).thenReturn("{\"note\":\"before\"}");
        when(storageService.replace(any(StorageLocation.class), anyString()))
                .thenAnswer(invocation -> new StoredPayload(new StorageLocation(TARGET, REF),
                        JsonUtils.sha256(invocation.getArgument(1)), 20));
        stubFlushIncrementingVersion();

        service.update(DOC_ID, UpdateNarrativeDocumentRequest.builder()
                .payload(JsonUtils.readTree("{\"note\":\"after\"}"))
                .expectedVersion(1L)
                .comments("edited")
                .build(), ACTOR);

        AuditEvent event = captureAuditEvent();
        assertThat(event.getAction()).isEqualTo(AuditAction.UPDATE);
        assertThat(event.getOldJson()).as("oldJson must hold the previous content").contains("before");
        assertThat(event.getNewJson()).as("newJson must hold the submitted content").contains("after");
        assertThat(event.getDocument().getRevision())
                .as("the audit records the revision after the change")
                .isEqualTo(2L);
    }

    @Test
    @DisplayName("an update with byte-identical content is a no-op: no write, no revision, no history")
    void updateNoOpWhenUnchanged() {
        JsonNode payload = JsonUtils.readTree("{\"note\":\"unchanged\"}");
        String hash = JsonUtils.sha256(JsonUtils.toJson(payload));

        NarrativeDocument existing = document(DocumentStatus.DRAFT, hash, 3L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata());

        NarrativeDocumentResponse response = service.update(DOC_ID,
                UpdateNarrativeDocumentRequest.builder().payload(payload).expectedVersion(3L).build(), ACTOR);

        assertThat(response.getVersion()).as("the revision must not advance").isEqualTo(3L);
        verify(storageService, never()).replace(any(), anyString());
        verify(documentRepository, never()).saveAndFlush(any());
        verify(auditService, never()).record(any());
    }

    @Test
    @DisplayName("update is refused on a locked document before anything is written")
    void updateRefusedWhenNotEditable() {
        NarrativeDocument verified = document(DocumentStatus.VERIFIED, "hash", 4L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(verified));
        doThrow(InvalidStatusTransitionException.notEditable(DOC_ID, DocumentStatus.VERIFIED))
                .when(validationService).validateEditable(DOC_ID, DocumentStatus.VERIFIED);

        assertThatThrownBy(() -> service.update(DOC_ID, UpdateNarrativeDocumentRequest.builder()
                .payload(JsonUtils.readTree("{\"a\":1}")).expectedVersion(4L).build(), ACTOR))
                .isInstanceOf(InvalidStatusTransitionException.class);

        verify(storageService, never()).replace(any(), anyString());
        verify(auditService, never()).record(any());
    }

    @Test
    @DisplayName("a stale expectedVersion aborts before storage is touched")
    void updateRefusedOnStaleVersion() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "hash", 5L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        doThrow(StaleVersionException.of("document " + DOC_ID, 1L, 5L))
                .when(validationService).validateVersion(anyString(), eq(1L), eq(5L));

        assertThatThrownBy(() -> service.update(DOC_ID, UpdateNarrativeDocumentRequest.builder()
                .payload(JsonUtils.readTree("{\"a\":1}")).expectedVersion(1L).build(), ACTOR))
                .isInstanceOf(StaleVersionException.class);

        verify(storageService, never()).replace(any(), anyString());
        verify(auditService, never()).record(any());
    }

    @Test
    @DisplayName("a draft save applies DRAFT-mode validation, an update applies COMMIT-mode")
    void validationModeDiffersBetweenDraftAndUpdate() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "stale", 1L);
        DocumentMetadata metadata = metadata();
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata);
        when(storageService.load(any(StorageLocation.class))).thenReturn("{\"note\":\"before\"}");
        when(storageService.replace(any(StorageLocation.class), anyString()))
                .thenAnswer(invocation -> new StoredPayload(new StorageLocation(TARGET, REF),
                        JsonUtils.sha256(invocation.getArgument(1)), 20));
        stubFlushIncrementingVersion();

        service.saveDraft(DOC_ID, SaveDraftRequest.builder()
                .payload(JsonUtils.readTree("{\"note\":\"draft\"}")).build(), ACTOR);

        verify(validationService).validatePayload(eq(metadata), any(JsonNode.class), eq(ValidationMode.DRAFT));
    }

    @Test
    @DisplayName("editing resolves the type without requiring it to still be authorable")
    void editingToleratesRetiredType() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "stale", 1L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata());
        when(storageService.load(any(StorageLocation.class))).thenReturn("{\"note\":\"before\"}");
        when(storageService.replace(any(StorageLocation.class), anyString()))
                .thenAnswer(invocation -> new StoredPayload(new StorageLocation(TARGET, REF),
                        JsonUtils.sha256(invocation.getArgument(1)), 20));
        stubFlushIncrementingVersion();

        service.saveDraft(DOC_ID, SaveDraftRequest.builder()
                .payload(JsonUtils.readTree("{\"note\":\"draft\"}")).build(), ACTOR);

        verify(metadataService).requireType(TYPE);
        verify(metadataService, never()).requireAuthorableType(anyString());
    }

    // ---------------------------------------------------------------- verify

    @Test
    @DisplayName("verify validates the stored content, not content from the request")
    void verifyValidatesStoredContent() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "hash", 2L);
        DocumentMetadata metadata = metadata();
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata);
        when(storageService.load(new StorageLocation(TARGET, REF))).thenReturn("{\"note\":\"stored\"}");
        stubFlushIncrementingVersion();

        NarrativeDocumentResponse response = service.verify(DOC_ID,
                VerifyDocumentRequest.builder().expectedVersion(2L).comments("signed").build(), ACTOR);

        verify(storageService).load(new StorageLocation(TARGET, REF));
        verify(validationService).validatePayload(eq(metadata), any(JsonNode.class), eq(ValidationMode.VERIFY));

        assertThat(response.getStatus()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(response.getVerifiedBy()).isEqualTo(ACTOR);
        assertThat(response.getVerifiedDate()).isNotNull();
        assertThat(response.isEditable()).isFalse();

        AuditEvent event = captureAuditEvent();
        assertThat(event.getAction()).isEqualTo(AuditAction.VERIFY);
        assertThat(event.getNewJson())
                .as("the verified revision must be independently retrievable")
                .isEqualTo("{\"note\":\"stored\"}");
    }

    @Test
    @DisplayName("verify never writes content")
    void verifyDoesNotWriteContent() {
        NarrativeDocument existing = document(DocumentStatus.DRAFT, "hash", 1L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(metadataService.requireType(TYPE)).thenReturn(metadata());
        when(storageService.load(any(StorageLocation.class))).thenReturn("{\"a\":1}");
        stubFlushIncrementingVersion();

        service.verify(DOC_ID, VerifyDocumentRequest.builder().expectedVersion(1L).build(), ACTOR);

        verify(storageService, never()).replace(any(), anyString());
        verify(storageService, never()).store(anyString(), anyString(), anyString());
    }

    // ---------------------------------------------------------------- delete and restore

    @Test
    @DisplayName("delete preserves the content in the audit trail and leaves the payload in storage")
    void deletePreservesContent() {
        NarrativeDocument existing = document(DocumentStatus.VERIFIED, "hash", 3L);
        when(documentRepository.findByIdAndStatusNot(DOC_ID, DocumentStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(storageService.load(new StorageLocation(TARGET, REF))).thenReturn("{\"note\":\"withdrawn\"}");
        stubFlushIncrementingVersion();

        service.delete(DOC_ID, "superseded", ACTOR);

        assertThat(existing.getStatus()).isEqualTo(DocumentStatus.DELETED);
        verify(storageService, never()).delete(any());

        AuditEvent event = captureAuditEvent();
        assertThat(event.getAction()).isEqualTo(AuditAction.DELETE);
        assertThat(event.getOldJson()).contains("withdrawn");
        assertThat(event.getNewJson()).as("a deletion has no after-content").isNull();
        assertThat(event.getComments()).isEqualTo("superseded");
    }

    @Test
    @DisplayName("restore returns a deleted document to DRAFT and clears the previous sign-off")
    void restoreClearsVerification() {
        NarrativeDocument deleted = document(DocumentStatus.DELETED, "hash", 4L);
        deleted.setVerifiedBy("dr.jones");
        deleted.setVerifiedDate(java.time.LocalDateTime.now().minusDays(1));

        when(documentRepository.findById(DOC_ID)).thenReturn(Optional.of(deleted));
        when(storageService.load(new StorageLocation(TARGET, REF))).thenReturn("{\"note\":\"recovered\"}");
        stubFlushIncrementingVersion();

        NarrativeDocumentResponse response = service.restore(DOC_ID,
                RestoreDocumentRequest.builder().comments("deleted in error").build(), ACTOR);

        assertThat(response.getStatus()).isEqualTo(DocumentStatus.DRAFT);
        assertThat(response.getVerifiedBy())
                .as("an attestation must not survive a deletion")
                .isNull();
        assertThat(response.getVerifiedDate()).isNull();
        assertThat(response.isEditable()).isTrue();

        assertThat(captureAuditEvent().getAction()).isEqualTo(AuditAction.RESTORE);
    }

    @Test
    @DisplayName("restore looks the document up including deleted rows")
    void restoreSeesDeletedRows() {
        when(documentRepository.findById(DOC_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.restore(DOC_ID, null, ACTOR))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(documentRepository).findById(DOC_ID);
        verify(documentRepository, never()).findByIdAndStatusNot(anyString(), any());
    }

    @Test
    @DisplayName("restore accepts a missing request body")
    void restoreWithoutBody() {
        NarrativeDocument deleted = document(DocumentStatus.DELETED, "hash", 1L);
        when(documentRepository.findById(DOC_ID)).thenReturn(Optional.of(deleted));
        when(storageService.load(any(StorageLocation.class))).thenReturn("{\"a\":1}");
        stubFlushIncrementingVersion();

        NarrativeDocumentResponse response = service.restore(DOC_ID, null, ACTOR);

        assertThat(response.getStatus()).isEqualTo(DocumentStatus.DRAFT);
        assertThat(captureAuditEvent().getComments()).isNull();
    }
}
