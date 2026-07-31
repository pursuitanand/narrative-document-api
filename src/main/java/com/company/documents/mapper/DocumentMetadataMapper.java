package com.company.documents.mapper;

import com.company.documents.dto.metadata.CreateDocumentMetadataRequest;
import com.company.documents.dto.metadata.DocumentMetadataResponse;
import com.company.documents.dto.metadata.UpdateDocumentMetadataRequest;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.json.ValidationRule;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts document-type configuration between its API and persistence representations.
 *
 * <h2>Normalisation lives here</h2>
 * <p>The business key is upper-cased and trimmed on the way in, once, at the boundary where a DTO becomes an entity.
 * Doing it here rather than in the service means no persistence path can create a row whose key differs only in case
 * from an existing one &mdash; which the unique constraint would not catch and which would produce two
 * configurations for what users regard as one document type.</p>
 *
 * <h2>Update is a mutation, not a construction</h2>
 * <p>{@link #applyUpdate} writes onto a managed entity rather than building a detached replacement. Building a new
 * instance and saving it would need the identifier, the version and the creation provenance copied across by hand;
 * forgetting any one of them would reset audit columns or defeat optimistic locking. Mutating the loaded entity makes
 * those fields impossible to lose, and JPA dirty-checking handles the rest.</p>
 */
@Component
public class DocumentMetadataMapper {

    /**
     * Builds a new configuration entity from a create request.
     *
     * @param request validated request
     * @param actor   acting user, recorded as the creator
     * @return an unsaved entity, active and at revision zero
     */
    public DocumentMetadata toEntity(CreateDocumentMetadataRequest request, String actor) {
        DocumentMetadata entity = DocumentMetadata.builder()
                .documentType(normaliseKey(request.getDocumentType()))
                .displayName(trim(request.getDisplayName()))
                .category(trim(request.getCategory()))
                .templateType(request.getTemplateType())
                .hasFooter(request.isHasFooter())
                .displayOnly(request.isDisplayOnly())
                .storageTarget(trim(request.getStorageTarget()))
                .preFill(request.getPreFill())
                .validationRules(copyRules(request.getValidationRules()))
                .active(true)
                .build();
        entity.setCreatedBy(actor);
        entity.setModifiedBy(actor);
        return entity;
    }

    /**
     * Applies a full replacement onto a managed configuration.
     *
     * <p>Every mutable field is assigned, including the ones the request omitted, because PUT means replacement: a
     * request without a {@code preFill} block removes the pre-fill configuration rather than leaving the previous one
     * in place. {@code documentType} and {@code active} are untouched &mdash; the key is immutable and reactivation
     * has its own operation.</p>
     *
     * @param entity  managed entity to modify
     * @param request validated replacement
     * @param actor   acting user, recorded as the modifier
     */
    public void applyUpdate(DocumentMetadata entity, UpdateDocumentMetadataRequest request, String actor) {
        entity.setDisplayName(trim(request.getDisplayName()));
        entity.setCategory(trim(request.getCategory()));
        entity.setTemplateType(request.getTemplateType());
        entity.setHasFooter(request.isHasFooter());
        entity.setDisplayOnly(request.isDisplayOnly());
        entity.setStorageTarget(trim(request.getStorageTarget()));
        entity.setPreFill(request.getPreFill());
        entity.setValidationRules(copyRules(request.getValidationRules()));
        entity.setModifiedBy(actor);
    }

    /**
     * @param entity persisted configuration
     * @return its API representation
     */
    public DocumentMetadataResponse toResponse(DocumentMetadata entity) {
        return DocumentMetadataResponse.builder()
                .id(entity.getId())
                .documentType(entity.getDocumentType())
                .displayName(entity.getDisplayName())
                .category(entity.getCategory())
                .templateType(entity.getTemplateType())
                .hasFooter(entity.isHasFooter())
                .displayOnly(entity.isDisplayOnly())
                .storageTarget(entity.getStorageTarget())
                .preFill(entity.getPreFill())
                .validationRules(entity.getValidationRules())
                .active(entity.isActive())
                .createdBy(entity.getCreatedBy())
                .createdDate(entity.getCreatedDate())
                .modifiedBy(entity.getModifiedBy())
                .modifiedDate(entity.getModifiedDate())
                .version(entity.getVersion())
                .build();
    }

    /**
     * Normalises a business key.
     *
     * @param documentType raw key from the request
     * @return the key trimmed and upper-cased
     */
    public String normaliseKey(String documentType) {
        return documentType == null ? null : documentType.trim().toUpperCase();
    }

    /**
     * Copies a rule list into a mutable list the entity owns.
     *
     * <p>A defensive copy, not ceremony: the request's list may be an immutable one produced by a Lombok
     * {@code @Singular} builder, and Hibernate needs a collection it can manage.</p>
     */
    private List<ValidationRule> copyRules(List<ValidationRule> rules) {
        return rules == null
                ? new ArrayList<ValidationRule>()
                : new ArrayList<ValidationRule>(rules);
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }
}
