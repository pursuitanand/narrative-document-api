package com.company.documents.service.impl;

import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.metadata.CreateDocumentMetadataRequest;
import com.company.documents.dto.metadata.DocumentMetadataResponse;
import com.company.documents.dto.metadata.DocumentMetadataSearchCriteria;
import com.company.documents.dto.metadata.UpdateDocumentMetadataRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.exception.DuplicateResourceException;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.mapper.DocumentMetadataMapper;
import com.company.documents.repository.DocumentMetadataRepository;
import com.company.documents.repository.NarrativeDocumentRepository;
import com.company.documents.repository.specification.DocumentMetadataSpecifications;
import com.company.documents.service.MetadataService;
import com.company.documents.service.ValidationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Function;

/**
 * Manages document-type configuration.
 *
 * <p>The service that replaces editing XML files. Every mutation is logged with the acting user, the affected key and
 * what changed structurally &mdash; never the configuration body, which can carry service addresses that belong in the
 * database rather than in a log aggregator.</p>
 */
@Slf4j
@Service
public class MetadataServiceImpl implements MetadataService {

    /** Picker order: category first, then label. Stable across pages, which creation order is not. */
    private static final Sort PICKER_ORDER = Sort.by(Sort.Order.asc("category"), Sort.Order.asc("displayName"));

    private final DocumentMetadataRepository metadataRepository;
    private final NarrativeDocumentRepository documentRepository;
    private final DocumentMetadataMapper mapper;
    private final ValidationService validationService;

    public MetadataServiceImpl(DocumentMetadataRepository metadataRepository,
                               NarrativeDocumentRepository documentRepository,
                               DocumentMetadataMapper mapper,
                               ValidationService validationService) {
        this.metadataRepository = metadataRepository;
        this.documentRepository = documentRepository;
        this.mapper = mapper;
        this.validationService = validationService;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DocumentMetadataResponse> search(DocumentMetadataSearchCriteria criteria) {
        Page<DocumentMetadata> page = metadataRepository.findAll(
                DocumentMetadataSpecifications.matching(criteria),
                criteria.toPageable(PICKER_ORDER));

        log.debug("Metadata search returned {} of {} configuration(s)",
                page.getNumberOfElements(), page.getTotalElements());

        return PageResponse.from(page, new Function<DocumentMetadata, DocumentMetadataResponse>() {
            @Override
            public DocumentMetadataResponse apply(DocumentMetadata entity) {
                return mapper.toResponse(entity);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentMetadataResponse getByDocumentType(String documentType) {
        return mapper.toResponse(requireType(documentType));
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentMetadata requireAuthorableType(String documentType) {
        DocumentMetadata metadata = requireType(documentType);
        validationService.validateTypeIsAuthorable(metadata);
        return metadata;
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentMetadata requireType(String documentType) {
        String key = mapper.normaliseKey(documentType);
        return metadataRepository.findByDocumentType(key)
                .orElseThrow(() -> ResourceNotFoundException.documentType(key));
    }

    @Override
    @Transactional
    public DocumentMetadataResponse create(CreateDocumentMetadataRequest request, String actor) {
        String key = mapper.normaliseKey(request.getDocumentType());
        validationService.validateDocumentTypeAvailable(key);

        DocumentMetadata entity = mapper.toEntity(request, actor);
        validationService.validateMetadataCoherence(entity);

        DocumentMetadata saved;
        try {
            saved = metadataRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            // The existence check above cannot see a concurrent transaction that has not committed yet, so the
            // unique constraint is the real arbiter. Translated here rather than left to bubble up, so two clients
            // racing to register the same type both get a comprehensible 409 instead of one getting a 500.
            log.warn("Concurrent create lost the race for document type {}", key);
            throw DuplicateResourceException.documentType(key);
        }

        log.info("Created document metadata type={} id={} templateType={} storageTarget={} preFill={} actor={}",
                saved.getDocumentType(), saved.getId(), saved.getTemplateType(), saved.getStorageTarget(),
                saved.hasPreFill(), actor);
        return mapper.toResponse(saved);
    }

    @Override
    @Transactional
    public DocumentMetadataResponse update(Long id, UpdateDocumentMetadataRequest request, String actor) {
        DocumentMetadata entity = metadataRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.metadataId(id));

        validationService.validateVersion("document metadata " + id,
                request.getExpectedVersion(), entity.getVersion());

        String previousTarget = entity.getStorageTarget();
        mapper.applyUpdate(entity, request, actor);
        validationService.validateMetadataCoherence(entity);

        DocumentMetadata saved = metadataRepository.saveAndFlush(entity);

        if (!saved.getStorageTarget().equals(previousTarget)) {
            // Worth a line of its own: existing documents keep the target they were created with, so after this the
            // type's documents live in two places. That is intended, and it is the sort of thing an operator needs to
            // be able to find later.
            log.info("Storage target for type {} changed from {} to {}; existing documents are unaffected",
                    saved.getDocumentType(), previousTarget, saved.getStorageTarget());
        }

        log.info("Updated document metadata type={} id={} revision={} actor={}",
                saved.getDocumentType(), saved.getId(), saved.getRevision(), actor);
        return mapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void retire(Long id, String actor) {
        DocumentMetadata entity = metadataRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.metadataId(id));

        if (!entity.isActive()) {
            // Idempotent: the caller's intent is already satisfied. Failing here would make a retried DELETE, which
            // is exactly what a client does after a timeout, look like an error.
            log.debug("Document metadata type={} is already retired", entity.getDocumentType());
            return;
        }

        long liveDocuments = documentRepository.countByDocumentTypeAndStatusNot(
                entity.getDocumentType(), DocumentStatus.DELETED);

        entity.setActive(false);
        entity.setModifiedBy(actor);
        metadataRepository.saveAndFlush(entity);

        // Retiring a type with live documents is permitted: withdrawing a template from use while its completed
        // instances stay valid is what retirement means. The count is logged so the decision is auditable.
        log.info("Retired document metadata type={} id={} liveDocuments={} actor={}",
                entity.getDocumentType(), id, liveDocuments, actor);
    }

    @Override
    @Transactional
    public DocumentMetadataResponse restore(Long id, String actor) {
        DocumentMetadata entity = metadataRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.metadataId(id));

        if (entity.isActive()) {
            log.debug("Document metadata type={} is already active", entity.getDocumentType());
            return mapper.toResponse(entity);
        }

        entity.setActive(true);
        entity.setModifiedBy(actor);
        DocumentMetadata saved = metadataRepository.saveAndFlush(entity);

        log.info("Restored document metadata type={} id={} actor={}", saved.getDocumentType(), id, actor);
        return mapper.toResponse(saved);
    }
}
