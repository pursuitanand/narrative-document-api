package com.company.documents.dto.metadata;

import com.company.documents.entity.enums.TemplateType;
import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.entity.json.ValidationRule;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response body for every document-metadata endpoint.
 *
 * <p>One response shape is used for single reads and for list results. Metadata rows are few and small,
 * so a trimmed "summary" projection would only force clients into a second round trip per row for no
 * measurable saving. Narrative documents are the opposite case and do get a summary projection &mdash;
 * see {@link com.company.documents.dto.narrative.NarrativeDocumentSummary}.</p>
 *
 * <p>{@code version} is part of the contract, not incidental: clients must echo it back as the
 * {@code expectedVersion} of an {@link UpdateDocumentMetadataRequest}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "A document type's configuration. One shape serves both single reads and list results:"
                    + " metadata rows are few and small, so a trimmed summary projection would only force clients"
                    + " into a second round trip per row for no measurable saving.")
public class DocumentMetadataResponse {

    /** Surrogate key, used to address the row in {@code PUT} and {@code DELETE}. */
    @Schema(description = "Surrogate key, used to address the row in PUT and DELETE", example = "1")
    private Long id;

    /** Immutable business key. */
    @Schema(description = "Immutable business key", example = "FAMILYPLANFRE")
    private String documentType;

    @Schema(example = "Family Plan")
    private String displayName;

    @Schema(example = "Family")
    private String category;

    private TemplateType templateType;

    private boolean hasFooter;

    private boolean displayOnly;

    /** Logical storage destination for narratives of this type. */
    @Schema(description = "Logical storage destination for narratives of this type",
            example = "family_plan_documents")
    private String storageTarget;

    /** Pre-fill provider configuration; absent when the type is authored from blank. */
    @Schema(description = "Pre-fill provider configuration; absent when the type is authored from blank")
    private PreFillConfig preFill;

    /** Configured payload constraints; empty when none are configured. */
    @Schema(description = "Configured payload constraints; empty when none are configured")
    private List<ValidationRule> validationRules;

    /** {@code false} once soft deleted. Retired types are still readable by key. */
    @Schema(description = "False once retired. Retired types are still readable by key, so a historical document"
                        + " can find the configuration it was authored under.")
    private boolean active;

    private String createdBy;

    private LocalDateTime createdDate;

    private String modifiedBy;

    private LocalDateTime modifiedDate;

    /** Current revision; echo back on update to avoid a lost update. */
    @Schema(description = "Current revision. Echo this back as `expectedVersion` when updating.", example = "0")
    private Long version;
}
