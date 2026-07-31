package com.company.documents.mapper;

import com.company.documents.dto.narrative.NarrativeDocumentResponse;
import com.company.documents.dto.narrative.NarrativeDocumentSummary;
import com.company.documents.entity.NarrativeDocument;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

/**
 * Converts narrative document headers into their API representations.
 *
 * <h2>The payload is a separate argument on purpose</h2>
 * <p>{@link #toResponse} takes the content alongside the entity rather than reading it from the entity, because the
 * entity does not hold it &mdash; content comes from the storage adapter. Making the caller supply it keeps the
 * mapper free of a storage dependency, and keeps it obvious at every call site that serving a full document costs a
 * storage read. {@link #toSummary} takes no payload at all, which is what makes search cheap.</p>
 *
 * <p>Neither method exposes {@code storageTarget}, {@code storageRef} or {@code contentHash}: those are how content
 * happens to be persisted today, and publishing them would turn an internal decision into a client contract.</p>
 */
@Component
public class NarrativeDocumentMapper {

    /**
     * @param entity  document header
     * @param payload content loaded from storage; {@code null} is permitted for a deleted document, whose content is
     *                intentionally not served
     * @return the full API representation
     */
    public NarrativeDocumentResponse toResponse(NarrativeDocument entity, JsonNode payload) {
        return NarrativeDocumentResponse.builder()
                .id(entity.getId())
                .documentType(entity.getDocumentType())
                .patientId(entity.getPatientId())
                .status(entity.getStatus())
                .payload(payload)
                // Computed from the lifecycle rules rather than left to the client to infer, so a UI hiding an edit
                // button and the API rejecting an edit always agree.
                .editable(entity.isEditable())
                .createdBy(entity.getCreatedBy())
                .createdDate(entity.getCreatedDate())
                .modifiedBy(entity.getModifiedBy())
                .modifiedDate(entity.getModifiedDate())
                .verifiedBy(entity.getVerifiedBy())
                .verifiedDate(entity.getVerifiedDate())
                .version(entity.getVersion())
                .build();
    }

    /**
     * @param entity document header
     * @return the payload-free projection used by search results
     */
    public NarrativeDocumentSummary toSummary(NarrativeDocument entity) {
        return NarrativeDocumentSummary.builder()
                .id(entity.getId())
                .documentType(entity.getDocumentType())
                .patientId(entity.getPatientId())
                .status(entity.getStatus())
                .editable(entity.isEditable())
                .createdBy(entity.getCreatedBy())
                .createdDate(entity.getCreatedDate())
                .modifiedBy(entity.getModifiedBy())
                .modifiedDate(entity.getModifiedDate())
                .verifiedBy(entity.getVerifiedBy())
                .verifiedDate(entity.getVerifiedDate())
                .version(entity.getVersion())
                .build();
    }
}
