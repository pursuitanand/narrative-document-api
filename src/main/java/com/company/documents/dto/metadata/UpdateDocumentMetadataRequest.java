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

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * Request body of {@code PUT /api/document-metadata/{id}}: full replacement of a document type's
 * configuration.
 *
 * <p>Note what is absent: {@code documentType} cannot be changed, and {@code active} cannot be set
 * here. Reactivation is a deliberate lifecycle operation with its own endpoint and audit trail, not a
 * side effect of an edit &mdash; a client that PUTs a stale body must not silently resurrect a retired
 * document type.</p>
 *
 * <p>PUT semantics are honoured strictly: every mutable field is replaced with the submitted value, so
 * omitting {@code preFill} removes the pre-fill configuration. {@link #expectedVersion} makes that safe
 * by rejecting a submission built from a stale read.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Full replacement of a document type's configuration. Note what is absent: `documentType`"
                    + " cannot be changed, and `active` cannot be set here — reactivation is a deliberate"
                    + " lifecycle operation with its own endpoint, not a side effect of an edit. PUT semantics are"
                    + " honoured strictly, so omitting `preFill` removes the pre-fill configuration.")
public class UpdateDocumentMetadataRequest {

    /** Label shown to end users. */
    @NotBlank(message = "displayName is required")
    @Size(max = 255, message = "displayName must not exceed 255 characters")
    @Schema(description = "Label shown to end users", example = "Family Plan (French)")
    private String displayName;

    /** Grouping used by the document picker. */
    @NotBlank(message = "category is required")
    @Size(max = 64, message = "category must not exceed 64 characters")
    @Schema(description = "Grouping used by the document picker", example = "Family")
    private String category;

    /** Rendering strategy. */
    @NotNull(message = "templateType is required")
    @Schema(description = "Rendering strategy")
    private TemplateType templateType;

    /** Whether the rendered document carries a footer. */
    @Schema(description = "Whether the rendered document carries a footer")
    private boolean hasFooter;

    /** Whether the document is read-only for end users. */
    @Schema(description = "Whether the document is read-only for end users")
    private boolean displayOnly;

    /**
     * Logical storage destination for <em>newly created</em> narratives of this type. Existing documents
     * keep the destination they were created with, so re-pointing a type never orphans stored content.
     */
    @NotBlank(message = "storageTarget is required")
    @Size(max = 128, message = "storageTarget must not exceed 128 characters")
    @Schema(description = "Logical storage destination for *newly created* narratives of this type. Existing"
                        + " documents keep the destination they were created with, so re-pointing a type never"
                        + " orphans stored content.",
            example = "family_plan_documents")
    private String storageTarget;

    /** Replacement pre-fill configuration; {@code null} removes it. */
    @Valid
    @Schema(description = "Replacement pre-fill configuration; omitting it removes the existing one")
    private PreFillConfig preFill;

    /** Replacement payload constraints; {@code null} or empty removes them. */
    @Valid
    @Schema(description = "Replacement payload constraints; omitting or emptying it removes the existing ones")
    private List<ValidationRule> validationRules;

    /**
     * Revision the client last read, echoed back to detect a lost update.
     *
     * <p>Required. The database {@code @Version} column alone cannot protect a REST update: the server
     * re-reads the row inside a fresh transaction, so without a client-supplied expectation two
     * sequential requests would both succeed and the first edit would vanish. A mismatch is reported as
     * {@code 409 Conflict}.</p>
     */
    @NotNull(message = "expectedVersion is required to prevent a lost update")
    @Schema(description = "Revision the client last read, echoed back to detect a lost update. A mismatch is a 409.",
            example = "0")
    private Long expectedVersion;
}
