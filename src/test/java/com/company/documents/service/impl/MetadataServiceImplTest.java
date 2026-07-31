package com.company.documents.service.impl;

import com.company.documents.dto.metadata.CreateDocumentMetadataRequest;
import com.company.documents.dto.metadata.DocumentMetadataResponse;
import com.company.documents.dto.metadata.UpdateDocumentMetadataRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.entity.enums.TemplateType;
import com.company.documents.exception.DuplicateResourceException;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.mapper.DocumentMetadataMapper;
import com.company.documents.repository.DocumentMetadataRepository;
import com.company.documents.repository.NarrativeDocumentRepository;
import com.company.documents.service.ValidationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests document-type configuration management.
 *
 * <p>Focuses on the behaviours that are easy to regress: key normalisation, the concurrent-create race that only the
 * database can arbitrate, and the idempotency of retire and restore.</p>
 */
@ExtendWith(MockitoExtension.class)
class MetadataServiceImplTest {

    private static final String ACTOR = "config.admin";

    @Mock private DocumentMetadataRepository metadataRepository;
    @Mock private NarrativeDocumentRepository documentRepository;
    @Mock private ValidationService validationService;

    private MetadataServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MetadataServiceImpl(metadataRepository, documentRepository,
                new DocumentMetadataMapper(), validationService);
    }

    private CreateDocumentMetadataRequest createRequest(String documentType) {
        return CreateDocumentMetadataRequest.builder()
                .documentType(documentType)
                .displayName("  Care Plan  ")
                .category(" Clinical ")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget("clinical_documents")
                .build();
    }

    private DocumentMetadata existing(boolean active, long version) {
        DocumentMetadata entity = DocumentMetadata.builder()
                .id(7L)
                .documentType("CAREPLAN")
                .displayName("Care Plan")
                .category("Clinical")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget("clinical_documents")
                .active(active)
                .build();
        entity.setCreatedBy("someone");
        entity.setVersion(version);
        return entity;
    }

    @Test
    @DisplayName("create normalises the business key and trims display fields")
    void createNormalisesKey() {
        when(metadataRepository.saveAndFlush(any(DocumentMetadata.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(createRequest("  careplan  "), ACTOR);

        ArgumentCaptor<DocumentMetadata> captor = ArgumentCaptor.forClass(DocumentMetadata.class);
        verify(metadataRepository).saveAndFlush(captor.capture());
        DocumentMetadata saved = captor.getValue();

        assertThat(saved.getDocumentType())
                .as("normalising at the boundary prevents two configurations differing only in case")
                .isEqualTo("CAREPLAN");
        assertThat(saved.getDisplayName()).isEqualTo("Care Plan");
        assertThat(saved.getCategory()).isEqualTo("Clinical");
        assertThat(saved.getCreatedBy()).isEqualTo(ACTOR);
        assertThat(saved.isActive()).isTrue();
    }

    @Test
    @DisplayName("create checks availability and coherence before persisting")
    void createValidatesFirst() {
        when(metadataRepository.saveAndFlush(any(DocumentMetadata.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(createRequest("CAREPLAN"), ACTOR);

        verify(validationService).validateDocumentTypeAvailable("CAREPLAN");
        verify(validationService).validateMetadataCoherence(any(DocumentMetadata.class));
    }

    @Test
    @DisplayName("a create that loses the unique-constraint race is reported as a duplicate, not a server error")
    void createTranslatesConstraintRace() {
        when(metadataRepository.saveAndFlush(any(DocumentMetadata.class)))
                .thenThrow(new DataIntegrityViolationException("uk_document_metadata_type"));

        assertThatThrownBy(() -> service.create(createRequest("CAREPLAN"), ACTOR))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("CAREPLAN");
    }

    @Test
    @DisplayName("update checks the client's revision and records the modifier")
    void updateChecksVersion() {
        DocumentMetadata entity = existing(true, 4L);
        when(metadataRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(metadataRepository.saveAndFlush(entity)).thenReturn(entity);

        service.update(7L, UpdateDocumentMetadataRequest.builder()
                .displayName("Renamed")
                .category("Clinical")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget("clinical_documents")
                .expectedVersion(4L)
                .build(), ACTOR);

        verify(validationService).validateVersion("document metadata 7", 4L, 4L);
        assertThat(entity.getDisplayName()).isEqualTo("Renamed");
        assertThat(entity.getModifiedBy()).isEqualTo(ACTOR);
    }

    @Test
    @DisplayName("update removes a pre-fill block that the request omits")
    void updateIsAFullReplacement() {
        DocumentMetadata entity = existing(true, 1L);
        entity.setPreFill(com.company.documents.entity.json.PreFillConfig.builder()
                .serviceType(com.company.documents.entity.enums.ServiceType.REST)
                .serviceName("old/service")
                .build());

        when(metadataRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(metadataRepository.saveAndFlush(entity)).thenReturn(entity);

        service.update(7L, UpdateDocumentMetadataRequest.builder()
                .displayName("Care Plan")
                .category("Clinical")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget("clinical_documents")
                .expectedVersion(1L)
                .build(), ACTOR);

        assertThat(entity.getPreFill())
                .as("PUT means replacement: an omitted block is removed, not retained")
                .isNull();
    }

    @Test
    @DisplayName("update of an unknown id is a 404-shaped failure")
    void updateUnknownId() {
        when(metadataRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, UpdateDocumentMetadataRequest.builder()
                .displayName("x").category("y").templateType(TemplateType.NARRATIVE)
                .storageTarget("z").expectedVersion(0L).build(), ACTOR))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("retire deactivates the row and counts the documents it affects")
    void retireDeactivates() {
        DocumentMetadata entity = existing(true, 0L);
        when(metadataRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(documentRepository.countByDocumentTypeAndStatusNot("CAREPLAN", DocumentStatus.DELETED))
                .thenReturn(3L);
        when(metadataRepository.saveAndFlush(entity)).thenReturn(entity);

        service.retire(7L, ACTOR);

        assertThat(entity.isActive()).isFalse();
        assertThat(entity.getModifiedBy()).isEqualTo(ACTOR);
        verify(documentRepository).countByDocumentTypeAndStatusNot("CAREPLAN", DocumentStatus.DELETED);
    }

    @Test
    @DisplayName("retiring an already retired type is a no-op, so a retried DELETE is not an error")
    void retireIsIdempotent() {
        when(metadataRepository.findById(7L)).thenReturn(Optional.of(existing(false, 1L)));

        service.retire(7L, ACTOR);

        verify(metadataRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("restore reactivates a retired type")
    void restoreReactivates() {
        DocumentMetadata entity = existing(false, 2L);
        when(metadataRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(metadataRepository.saveAndFlush(entity)).thenReturn(entity);

        DocumentMetadataResponse response = service.restore(7L, ACTOR);

        assertThat(response.isActive()).isTrue();
        assertThat(entity.getModifiedBy()).isEqualTo(ACTOR);
    }

    @Test
    @DisplayName("restoring an active type is a no-op")
    void restoreIsIdempotent() {
        when(metadataRepository.findById(7L)).thenReturn(Optional.of(existing(true, 1L)));

        DocumentMetadataResponse response = service.restore(7L, ACTOR);

        assertThat(response.isActive()).isTrue();
        verify(metadataRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("reads resolve retired types too, so historical documents stay renderable")
    void readsSeeRetiredTypes() {
        when(metadataRepository.findByDocumentType("CAREPLAN")).thenReturn(Optional.of(existing(false, 1L)));

        DocumentMetadataResponse response = service.getByDocumentType("careplan");

        assertThat(response.isActive()).isFalse();
        assertThat(response.getDocumentType()).isEqualTo("CAREPLAN");
    }

    @Test
    @DisplayName("requireAuthorableType enforces the authorable check, requireType does not")
    void authorableVersusPlainLookup() {
        DocumentMetadata retired = existing(false, 1L);
        when(metadataRepository.findByDocumentType("CAREPLAN")).thenReturn(Optional.of(retired));

        service.requireType("CAREPLAN");
        verify(validationService, never()).validateTypeIsAuthorable(any());

        service.requireAuthorableType("CAREPLAN");
        verify(validationService).validateTypeIsAuthorable(retired);
    }

    @Test
    @DisplayName("an unknown type is reported with the normalised key")
    void unknownTypeReportsNormalisedKey() {
        when(metadataRepository.findByDocumentType("NOSUCH")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByDocumentType(" nosuch "))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("NOSUCH");

        // Queried with the normalised key, never the raw input.
        verify(metadataRepository).findByDocumentType("NOSUCH");
    }
}
