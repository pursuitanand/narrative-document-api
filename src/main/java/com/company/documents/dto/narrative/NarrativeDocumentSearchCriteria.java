package com.company.documents.dto.narrative;

import com.company.documents.dto.common.PagedCriteria;
import com.company.documents.entity.enums.DocumentStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Filter for narrative-document search, bound from the query string.
 *
 * <p>Filters combine with AND and every one is optional, but an <em>entirely</em> unfiltered search is
 * rejected: "return every clinical document in the system, newest first" is never a legitimate query
 * from this API, and allowing it invites both a table scan and a bulk data extraction. At least one
 * discriminator must be supplied &mdash; see {@link #isAtLeastOneFilterPresent()}.</p>
 *
 * <p>Soft-deleted documents are excluded unless {@link #status} explicitly asks for
 * {@link DocumentStatus#DELETED}, so a deleted document cannot reappear in a routine list.</p>
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
public class NarrativeDocumentSearchCriteria extends PagedCriteria {

    /** Subject of the narrative; the most selective filter and the usual entry point. */
    @Size(max = 64, message = "patientId filter must not exceed 64 characters")
    @Schema(description = "Subject of the narrative; the most selective filter and the usual entry point",
            example = "P123456")
    private String patientId;

    /** Configured document type; case-insensitive exact match. */
    @Size(max = 64, message = "documentType filter must not exceed 64 characters")
    @Schema(description = "Configured document type; case-insensitive exact match", example = "FAMILYPLANFRE")
    private String documentType;

    /** Lifecycle state. Supply {@link DocumentStatus#DELETED} to inspect soft-deleted documents. */
    @Schema(description = "Lifecycle state. Soft-deleted documents are excluded unless this asks for DELETED"
                        + " explicitly.")
    private DocumentStatus status;

    /** Author; case-insensitive exact match. */
    @Size(max = 64, message = "createdBy filter must not exceed 64 characters")
    @Schema(description = "Author; case-insensitive exact match", example = "jsmith")
    private String createdBy;

    /** Inclusive lower bound on creation date. */
    @Schema(description = "Inclusive lower bound on creation date", example = "2026-01-01")
    private LocalDate createdFrom;

    /** Inclusive upper bound on creation date. */
    @Schema(description = "Inclusive upper bound on creation date", example = "2026-12-31")
    private LocalDate createdTo;

    /**
     * @return {@code true} when the caller supplied at least one discriminating filter
     */
    @JsonIgnore
    @AssertTrue(message = "supply at least one of patientId, documentType, status or createdBy")
    public boolean isAtLeastOneFilterPresent() {
        return hasText(patientId) || hasText(documentType) || status != null || hasText(createdBy);
    }

    /**
     * @return {@code true} when the supplied date range is coherent
     */
    @JsonIgnore
    @AssertTrue(message = "createdFrom must not be after createdTo")
    public boolean isDateRangeValid() {
        return createdFrom == null || createdTo == null || !createdFrom.isAfter(createdTo);
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
