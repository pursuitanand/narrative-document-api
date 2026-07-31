package com.company.documents.entity.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * Response contract of a pre-fill service.
 *
 * <p>Replaces the legacy {@code <outputClass>} / {@code <prefillData>} XML elements.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Response contract of a pre-fill service. Replaces the legacy `<outputClass>` and"
                    + " `<prefillData>` XML elements.")
public class PreFillOutput implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Logical name of the provider response contract (legacy: fully qualified class name such as
     * {@code org.prs.impact.xmlstruct.outputstructs.REST00SO}).
     */
    @NotBlank(message = "preFill output className is required")
    @Schema(description = "Logical name of the provider response contract",
            example = "org.prs.impact.xmlstruct.outputstructs.REST00SO")
    private String className;

    /**
     * Accessor on the response contract that yields the pre-fill payload
     * (legacy: {@code <prefillData getMethod="getPrefillData"/>}).
     */
    @NotBlank(message = "preFill output getter is required")
    @Schema(description = "Accessor on the response contract that yields the pre-fill payload",
            example = "getPrefillData")
    private String getter;

    /**
     * Optional JSON pointer applied to the extracted payload, allowing a provider that returns a
     * larger envelope to be reused for a narrower document type without a new provider method.
     */
    @Schema(description = "JSON pointer applied to the extracted payload, so a provider that returns a larger"
                        + " envelope can be reused for a narrower document type without a new provider method",
            example = "/familyPlan/details")
    private String payloadPointer;
}
