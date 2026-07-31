package com.company.documents.service.impl;

import com.company.documents.audit.AuditEvent;
import com.company.documents.audit.JsonDiffCalculator;
import com.company.documents.dto.audit.DocumentVersionDiffResponse;
import com.company.documents.dto.audit.DocumentVersionResponse;
import com.company.documents.entity.DocumentAudit;
import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.AuditAction;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.mapper.DocumentAuditMapper;
import com.company.documents.repository.DocumentAuditRepository;
import com.company.documents.repository.NarrativeDocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Tests history recording and retrieval.
 *
 * <p>The important assertions here are that the recorded revision is read from the document rather than trusted from the
 * caller, and that a reversed comparison request is normalised instead of producing an inverted diff that would read as
 * though every addition were a deletion.</p>
 */
@ExtendWith(MockitoExtension.class)
class AuditServiceImplTest {

    private static final String DOC_ID = "doc-1";

    @Mock private DocumentAuditRepository auditRepository;
    @Mock private NarrativeDocumentRepository documentRepository;

    private AuditServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuditServiceImpl(auditRepository, documentRepository,
                new DocumentAuditMapper(), new JsonDiffCalculator());
    }

    private NarrativeDocument document(long version, DocumentStatus status) {
        NarrativeDocument document = NarrativeDocument.builder()
                .id(DOC_ID)
                .documentType("PROGRESSNOTE")
                .patientId("P-1")
                .status(status)
                .storageTarget("clinical_documents")
                .storageRef("clinical_documents/" + DOC_ID)
                .build();
        document.setVersion(version);
        return document;
    }

    private DocumentAudit entry(long revision, AuditAction action, String newJson) {
        return DocumentAudit.builder()
                .auditId(revision + 100)
                .documentId(DOC_ID)
                .documentType("PROGRESSNOTE")
                .revision(revision)
                .action(action)
                .status(DocumentStatus.DRAFT)
                .modifiedBy("dr.smith")
                .modifiedDate(LocalDateTime.now())
                .newJson(newJson)
                .build();
    }

    @Test
    @DisplayName("the recorded revision, type and status come from the document, not from the caller")
    void recordReadsStateFromDocument() {
        NarrativeDocument document = document(5L, DocumentStatus.VERIFIED);

        service.record(AuditEvent.builder()
                .document(document)
                .action(AuditAction.VERIFY)
                .oldJson("{\"a\":1}")
                .newJson("{\"a\":1}")
                .actor("dr.jones")
                .comments("signed")
                .build());

        ArgumentCaptor<DocumentAudit> captor = ArgumentCaptor.forClass(DocumentAudit.class);
        org.mockito.Mockito.verify(auditRepository).save(captor.capture());
        DocumentAudit saved = captor.getValue();

        assertThat(saved.getRevision())
                .as("a caller cannot record a revision that disagrees with the document")
                .isEqualTo(5L);
        assertThat(saved.getStatus()).isEqualTo(DocumentStatus.VERIFIED);
        assertThat(saved.getDocumentType()).isEqualTo("PROGRESSNOTE");
        assertThat(saved.getDocumentId()).isEqualTo(DOC_ID);
        assertThat(saved.getModifiedBy()).isEqualTo("dr.jones");
        assertThat(saved.getAction()).isEqualTo(AuditAction.VERIFY);
        assertThat(saved.getComments()).isEqualTo("signed");
    }

    @Test
    @DisplayName("an unpersisted document records revision zero rather than null")
    void recordHandlesNullVersion() {
        NarrativeDocument document = document(0L, DocumentStatus.DRAFT);
        document.setVersion(null);

        service.record(AuditEvent.builder()
                .document(document).action(AuditAction.CREATE).newJson("{}").actor("a").build());

        ArgumentCaptor<DocumentAudit> captor = ArgumentCaptor.forClass(DocumentAudit.class);
        org.mockito.Mockito.verify(auditRepository).save(captor.capture());
        assertThat(captor.getValue().getRevision()).isZero();
    }

    @Test
    @DisplayName("history for an identifier that was never a document is refused, not returned empty")
    void historyRequiresDocumentToExist() {
        when(documentRepository.existsById("nope")).thenReturn(false);

        assertThatThrownBy(() -> service.getHistory("nope", new com.company.documents.dto.audit.AuditHistoryCriteria()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("a version that was never recorded is refused")
    void unknownRevision() {
        when(documentRepository.existsById(DOC_ID)).thenReturn(true);
        when(auditRepository.findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(DOC_ID, 9L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getVersion(DOC_ID, 9L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("revision 9");
    }

    @Test
    @DisplayName("a version is served from its own snapshot")
    void versionServedFromSnapshot() {
        when(documentRepository.existsById(DOC_ID)).thenReturn(true);
        when(auditRepository.findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(DOC_ID, 2L))
                .thenReturn(Optional.of(entry(2L, AuditAction.UPDATE, "{\"note\":\"v2\"}")));

        DocumentVersionResponse response = service.getVersion(DOC_ID, 2L);

        assertThat(response.getRevision()).isEqualTo(2L);
        assertThat(response.getPayload().get("note").asText()).isEqualTo("v2");
        assertThat(response.getAction()).isEqualTo(AuditAction.UPDATE);
    }

    @Test
    @DisplayName("a reversed comparison is normalised, not inverted")
    void compareNormalisesRevisionOrder() {
        when(documentRepository.existsById(DOC_ID)).thenReturn(true);
        when(auditRepository.findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(DOC_ID, 1L))
                .thenReturn(Optional.of(entry(1L, AuditAction.CREATE, "{\"note\":\"old\"}")));
        when(auditRepository.findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(DOC_ID, 4L))
                .thenReturn(Optional.of(entry(4L, AuditAction.UPDATE, "{\"note\":\"new\"}")));

        DocumentVersionDiffResponse forwards = service.compare(DOC_ID, 1L, 4L);
        DocumentVersionDiffResponse backwards = service.compare(DOC_ID, 4L, 1L);

        assertThat(forwards.getFromRevision()).isEqualTo(1L);
        assertThat(forwards.getToRevision()).isEqualTo(4L);
        assertThat(backwards.getFromRevision())
                .as("passing the pair the wrong way round must not invert the diff")
                .isEqualTo(1L);
        assertThat(backwards.getToRevision()).isEqualTo(4L);

        assertThat(forwards.getChangeCount()).isEqualTo(1);
        assertThat(forwards.getChanges().get(0).getOldValue().asText()).isEqualTo("old");
        assertThat(forwards.getChanges().get(0).getNewValue().asText()).isEqualTo("new");
        assertThat(forwards.getChangedBy()).isEqualTo("dr.smith");
    }

    @Test
    @DisplayName("comparing a revision with itself reports no changes")
    void compareIdenticalRevisions() {
        when(documentRepository.existsById(DOC_ID)).thenReturn(true);
        when(auditRepository.findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(DOC_ID, 3L))
                .thenReturn(Optional.of(entry(3L, AuditAction.UPDATE, "{\"note\":\"same\"}")));

        DocumentVersionDiffResponse diff = service.compare(DOC_ID, 3L, 3L);

        assertThat(diff.getChangeCount()).isZero();
        assertThat(diff.getChanges()).isEmpty();
    }
}
