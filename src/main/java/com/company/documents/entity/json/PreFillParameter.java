package com.company.documents.entity.json;

import com.company.documents.entity.enums.ParameterType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import java.io.Serializable;

/**
 * One input parameter passed to a pre-fill service.
 *
 * <p>Replaces the legacy {@code <parameter>} XML element:</p>
 * <pre>
 * &lt;parameter name="idFamilyPlanEvent" requestName="pFamilyPlanEvent"
 *            setMethod="setIdFamilyPlanEvent" type="int"/&gt;
 * </pre>
 *
 * <p>The legacy {@code setMethod} attribute is deliberately <em>not</em> carried over as a required
 * field: a setter name is an implementation detail of the provider's input class and can be derived
 * from {@link #name}. It is kept as an optional override for legacy classes that do not follow the
 * JavaBean convention.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One input parameter passed to a pre-fill service. Replaces the legacy `<parameter>` XML"
                    + " element.")
public class PreFillParameter implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Canonical parameter name, used to derive the setter when {@link #setMethod} is absent. */
    @NotBlank(message = "parameter name is required")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]*$",
            message = "parameter name must be a valid identifier")
    @Schema(description = "Canonical parameter name, used to derive the setter when `setMethod` is absent",
            example = "idFamilyPlanEvent")
    private String name;

    /** Name of the inbound HTTP request attribute this parameter is bound from. */
    @NotBlank(message = "parameter requestName is required")
    @Schema(description = "Key this parameter is bound from in the caller's `preFillParameters` map",
            example = "pFamilyPlanEvent")
    private String requestName;

    /** Logical type used to coerce the request value before invoking the provider. */
    @NotNull(message = "parameter type is required")
    @Schema(description = "Logical type used to coerce the request value before invoking the provider")
    private ParameterType type;

    /** {@code true} when the pre-fill call cannot be attempted without this parameter. */
    @Builder.Default
    @Schema(description = "Whether the pre-fill call can be attempted without this parameter",
            defaultValue = "true")
    private boolean required = true;

    /**
     * Optional explicit setter name on the provider input class, for legacy classes that do not
     * follow the JavaBean naming convention. When {@code null}, {@code set<Name>} is assumed.
     */
    @Schema(description = "Explicit setter name on the provider input class, for legacy classes that do not follow"
                        + " the JavaBean convention. When omitted, `set<Name>` is assumed.",
            example = "setIdFamilyPlanEvent")
    private String setMethod;
}
