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
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * Request body of {@code POST /api/document-metadata}: registration of a new document type.
 *
 * <p>Separate from {@link UpdateDocumentMetadataRequest} because {@code documentType} is the immutable
 * business key. Sharing one DTO between create and update would either make the key look editable or
 * require validation groups to hide it &mdash; two distinct types state the contract plainly and let
 * Bean Validation enforce it without conditional logic.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Registration of a new document type. Separate from the update request because"
                    + " `documentType` is the immutable business key: two distinct types state that plainly"
                    + " instead of hiding it behind validation groups.")
public class CreateDocumentMetadataRequest {

    /**
     * Immutable business key, for example {@code FAMILYPLANFRE}. Constrained to upper-case
     * alphanumerics because it appears in URLs and is compared verbatim against stored documents; a
     * case-varying key would silently create a second, unreachable configuration.
     */
    @NotBlank(message = "documentType is required")
    @Pattern(regexp = "^[A-Z0-9_]{3,64}$",
            message = "documentType must be 3-64 characters of A-Z, 0-9 or underscore")
    @Schema(description = "Immutable business key. Upper-case only because it appears in URLs and is compared"
                        + " verbatim against stored documents; a case-varying key would silently create a second,"
                        + " unreachable configuration.",
            example = "FAMILYPLANFRE")
    private String documentType;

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

    /** Whether the rendered document carries a footer. Defaults to {@code false} when omitted. */
    @Builder.Default
    @Schema(description = "Whether the rendered document carries a footer", defaultValue = "false")
    private boolean hasFooter = false;

    /** Whether the document is read-only for end users. Defaults to {@code false} when omitted. */
    @Builder.Default
    @Schema(description = "Whether the document is read-only for end users", defaultValue = "false")
    private boolean displayOnly = false;

    /**
     * Logical storage destination for narratives of this type. Required: leaving it implicit would make
     * the location of a document type's content depend on a default that could later change.
     */
    @NotBlank(message = "storageTarget is required")
    @Size(max = 128, message = "storageTarget must not exceed 128 characters")
    @Schema(description = "Logical storage destination for narratives of this type. Required: leaving it implicit"
                        + " would make the location of a document type's content depend on a default that could"
                        + " later change.",
            example = "family_plan_documents")
    private String storageTarget;

    /** Pre-fill provider configuration; omit for document types authored from blank. */
    @Valid
    @Schema(description = "Pre-fill provider configuration; omit for document types authored from blank")
    private PreFillConfig preFill;

    /** Payload constraints for this type; omit when there are none. */
    @Valid
    @Schema(description = "Payload constraints for this type; omit when there are none")
    private List<ValidationRule> validationRules;
}
