package com.company.documents.dto.metadata;

import com.company.documents.dto.common.PagedCriteria;
import com.company.documents.entity.enums.TemplateType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import javax.validation.constraints.Size;

/**
 * Filter for {@code GET /api/document-metadata}, bound from the query string.
 *
 * <p>Every filter is optional and they combine with AND. Absent filters are omitted from the query
 * rather than compared against {@code NULL}, so an unfiltered call is a plain indexed scan.</p>
 *
 * <p>{@link #includeInactive} defaults to {@code false}: a caller must ask explicitly to see retired
 * document types, so the common case cannot accidentally offer a withdrawn type to a clinician.</p>
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
public class DocumentMetadataSearchCriteria extends PagedCriteria {

    /** Exact business key match; case-insensitive for caller convenience. */
    @Size(max = 64, message = "documentType filter must not exceed 64 characters")
    @Schema(description = "Exact business key match; case-insensitive", example = "FAMILYPLANFRE")
    private String documentType;

    /** Exact category match; case-insensitive. */
    @Size(max = 64, message = "category filter must not exceed 64 characters")
    @Schema(description = "Exact category match; case-insensitive", example = "Clinical")
    private String category;

    /** Exact rendering-strategy match. */
    @Schema(description = "Exact rendering-strategy match")
    private TemplateType templateType;

    /** {@code true} to include soft-deleted configurations in the result. */
    @Schema(description = "Include retired configurations. Defaults to false, so the common case cannot"
                        + " accidentally offer a withdrawn type to a clinician.",
            defaultValue = "false")
    private boolean includeInactive = false;
}
