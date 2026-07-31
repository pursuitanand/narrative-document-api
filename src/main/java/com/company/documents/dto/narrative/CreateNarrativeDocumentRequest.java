package com.company.documents.dto.narrative;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.Map;

/**
 * Request body of {@code POST /api/documents}: creation of a narrative document.
 *
 * <p>A document is born either from content the client already has, or from the pre-fill provider
 * configured on its document type &mdash; never from both, since the second would silently discard the
 * first. {@link #isValidContentSource()} enforces that at the API boundary.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Creation of a narrative document. Supply either `payload` or `usePreFill=true`, never both:"
                    + " the second would silently discard the first.")
public class CreateNarrativeDocumentRequest {

    /** Configured document type this document is an instance of. */
    @NotBlank(message = "documentType is required")
    @Pattern(regexp = "^[A-Z0-9_]{3,64}$",
            message = "documentType must be 3-64 characters of A-Z, 0-9 or underscore")
    @Schema(description = "Configured document type this document is an instance of", example = "FAMILYPLANFRE")
    private String documentType;

    /** Subject of the narrative. */
    @NotBlank(message = "patientId is required")
    @Size(max = 64, message = "patientId must not exceed 64 characters")
    @Schema(description = "Subject of the narrative", example = "P123456")
    private String patientId;

    /**
     * The narrative content.
     *
     * <p>Typed as {@link JsonNode} rather than a fixed DTO: the payload shape is defined per document
     * type by configuration, not by this service's compiled contract. Jackson still guarantees the body
     * is well-formed JSON, and the configured {@link com.company.documents.entity.json.ValidationRule}s
     * check its contents. Required unless {@link #usePreFill} is set.</p>
     */
    private JsonNode payload;

    /**
     * {@code true} to populate the initial content from the document type's configured pre-fill
     * provider instead of supplying {@link #payload}.
     */
    @Builder.Default
    @Schema(description = "Populate the initial content from the document type's configured pre-fill provider"
                        + " instead of supplying `payload`", defaultValue = "false")
    private boolean usePreFill = false;

    /**
     * Values bound to the configured pre-fill input parameters, keyed by
     * {@link com.company.documents.entity.json.PreFillParameter#getRequestName()}. Ignored when
     * {@link #usePreFill} is {@code false}.
     */
    @Schema(description = "Values bound to the configured pre-fill input parameters, keyed by the parameter's"
                        + " `requestName`. Ignored when `usePreFill` is false.",
            example = "{\"patientId\":\"P123456\",\"encounterId\":\"E9981\"}")
    private Map<String, String> preFillParameters;

    /** Optional reason recorded on the {@code CREATE} audit entry. */
    @Size(max = 500, message = "comments must not exceed 500 characters")
    @Schema(description = "Reason recorded on the CREATE audit entry", example = "initial draft")
    private String comments;

    /**
     * Cross-field rule evaluated by Bean Validation.
     *
     * <p>Named as a JavaBean getter on purpose: Hibernate Validator only applies property constraints to
     * {@code isXxx} / {@code getXxx} methods, so a differently named method would be silently ignored
     * during bean cascade validation.</p>
     *
     * @return {@code true} when exactly one content source was requested
     */
    @JsonIgnore
    @AssertTrue(message = "supply either payload or usePreFill=true, but not both")
    public boolean isValidContentSource() {
        return usePreFill ^ (payload != null && !payload.isNull());
    }
}
