package com.company.documents.service.impl;

import com.company.documents.entity.DocumentPayload;
import com.company.documents.exception.DocumentStorageException;
import com.company.documents.repository.DocumentPayloadRepository;
import com.company.documents.service.StorageLocation;
import com.company.documents.service.StoredPayload;
import com.company.documents.util.JsonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the database storage adapter.
 *
 * <p>Verifies the contract the interface promises and the domain relies on: idempotency per location, an integrity
 * failure when a header references content that is absent, and a delete that tolerates an already-absent payload.</p>
 */
@ExtendWith(MockitoExtension.class)
class DatabaseDocumentStorageServiceTest {

    private static final String DOC_ID = "doc-42";
    private static final String TARGET = "clinical_documents";
    private static final String REF = TARGET + "/" + DOC_ID;
    private static final String JSON = "{\"note\":\"content\"}";

    @Mock private DocumentPayloadRepository payloadRepository;

    private DatabaseDocumentStorageService service;

    @BeforeEach
    void setUp() {
        service = new DatabaseDocumentStorageService(payloadRepository);
    }

    @Test
    @DisplayName("a first store inserts a payload and returns its fingerprint and size")
    void storeInserts() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.empty());

        StoredPayload stored = service.store(DOC_ID, TARGET, JSON);

        assertThat(stored.getLocation()).isEqualTo(new StorageLocation(TARGET, REF));
        assertThat(stored.getContentHash()).isEqualTo(JsonUtils.sha256(JSON));
        assertThat(stored.getSizeBytes()).isEqualTo(JSON.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);

        ArgumentCaptor<DocumentPayload> captor = ArgumentCaptor.forClass(DocumentPayload.class);
        verify(payloadRepository).save(captor.capture());
        assertThat(captor.getValue().getDocumentId()).isEqualTo(DOC_ID);
        assertThat(captor.getValue().getPayloadJson()).isEqualTo(JSON);
    }

    @Test
    @DisplayName("storing twice to the same location overwrites rather than duplicating")
    void storeIsIdempotent() {
        DocumentPayload existing = DocumentPayload.builder()
                .storageRef(REF).documentId(DOC_ID).payloadJson("{\"old\":true}")
                .contentHash("old-hash").sizeBytes(13).build();
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.of(existing));

        service.store(DOC_ID, TARGET, JSON);

        assertThat(existing.getPayloadJson()).isEqualTo(JSON);
        assertThat(existing.getContentHash()).isEqualTo(JsonUtils.sha256(JSON));
        verify(payloadRepository).save(existing);
    }

    @Test
    @DisplayName("multi-byte content is sized in bytes, not characters")
    void sizeIsInBytes() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.empty());

        String multiByte = "{\"note\":\"café\"}";
        StoredPayload stored = service.store(DOC_ID, TARGET, multiByte);

        assertThat(stored.getSizeBytes())
                .as("an accented character costs two bytes in UTF-8")
                .isEqualTo(multiByte.length() + 1);
    }

    @Test
    @DisplayName("replace overwrites the payload at an existing location")
    void replaceOverwrites() {
        DocumentPayload existing = DocumentPayload.builder()
                .storageRef(REF).documentId(DOC_ID).payloadJson("{\"old\":true}")
                .contentHash("old-hash").sizeBytes(13).build();
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.of(existing));

        StoredPayload stored = service.replace(new StorageLocation(TARGET, REF), JSON);

        assertThat(stored.getContentHash()).isEqualTo(JsonUtils.sha256(JSON));
        assertThat(existing.getPayloadJson()).isEqualTo(JSON);
    }

    @Test
    @DisplayName("replacing content that storage does not hold is an integrity failure")
    void replaceMissingPayload() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replace(new StorageLocation(TARGET, REF), JSON))
                .isInstanceOf(DocumentStorageException.class)
                .hasMessageContaining(REF);
    }

    @Test
    @DisplayName("load returns the payload exactly as written")
    void loadReturnsPayload() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.of(
                DocumentPayload.builder().storageRef(REF).documentId(DOC_ID)
                        .payloadJson(JSON).contentHash("h").sizeBytes(1).build()));

        assertThat(service.load(new StorageLocation(TARGET, REF))).isEqualTo(JSON);
    }

    @Test
    @DisplayName("a header referencing absent content fails as a storage error, not a not-found")
    void loadMissingPayload() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.load(new StorageLocation(TARGET, REF)))
                .isInstanceOf(DocumentStorageException.class)
                .hasMessageContaining("absent from storage");
    }

    @Test
    @DisplayName("deleting an absent payload is not an error, so the operation stays idempotent")
    void deleteIsIdempotent() {
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.empty());

        assertThatCode(() -> service.delete(new StorageLocation(TARGET, REF))).doesNotThrowAnyException();
        verify(payloadRepository, never()).delete(any(DocumentPayload.class));
    }

    @Test
    @DisplayName("delete removes an existing payload")
    void deleteRemoves() {
        DocumentPayload existing = DocumentPayload.builder()
                .storageRef(REF).documentId(DOC_ID).payloadJson(JSON).contentHash("h").sizeBytes(1).build();
        when(payloadRepository.findByStorageRef(REF)).thenReturn(Optional.of(existing));

        service.delete(new StorageLocation(TARGET, REF));

        verify(payloadRepository).delete(existing);
    }

    @Test
    @DisplayName("a storage target too long to form a handle fails loudly rather than being truncated")
    void oversizeTargetRejected() {
        StringBuilder longTarget = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            longTarget.append('t');
        }

        assertThatThrownBy(() -> service.store(DOC_ID, longTarget.toString(), JSON))
                .isInstanceOf(DocumentStorageException.class)
                .hasMessageContaining("longer than 200");
    }

    @Test
    @DisplayName("supports() accepts any configured target while the database is the only adapter")
    void supportsAnyTarget() {
        assertThat(service.supports(TARGET)).isTrue();
        assertThat(service.supports(null)).isFalse();
        assertThat(service.supports("  ")).isFalse();
    }

    @Test
    @DisplayName("a storage location requires both parts")
    void locationRequiresBothParts() {
        assertThatThrownBy(() -> new StorageLocation(null, REF)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StorageLocation(TARGET, " ")).isInstanceOf(IllegalArgumentException.class);
    }
}
