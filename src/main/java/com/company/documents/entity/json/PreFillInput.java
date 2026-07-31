package com.company.documents.entity.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Singular;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;

/**
 * Request contract of a pre-fill service.
 *
 * <p>Replaces the legacy {@code <inputClass>} XML element.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Request contract of a pre-fill service. Replaces the legacy `<inputClass>` XML element.")
public class PreFillInput implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Logical name of the provider request contract (legacy: fully qualified class name such as
     * {@code org.prs.impact.xmlstruct.inputstructs.REST00SI}). Kept as an opaque string so the
     * metadata does not depend on classes being present on this service's classpath.
     */
    @NotBlank(message = "preFill input className is required")
    @Schema(description = "Logical name of the provider request contract. Kept as an opaque string so the metadata"
                        + " does not depend on classes being present on this service's classpath.",
            example = "org.prs.impact.xmlstruct.inputstructs.REST00SI")
    private String className;

    /** Parameters bound from the inbound request, in declaration order. */
    @Valid
    @Singular
    @Schema(description = "Parameters bound from the inbound request, in declaration order")
    private List<PreFillParameter> parameters;
}
